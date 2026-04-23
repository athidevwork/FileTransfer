package com.tch.reportFileTransfer.service;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import static java.nio.file.StandardWatchEventKinds.ENTRY_CREATE;
import static java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.tch.reportFileTransfer.entity.ParticipantRouteConfigEntity;
import com.tch.reportFileTransfer.process.FileEventProcessor;
import com.tch.reportFileTransfer.process.PriorityEventQueues;
import com.tch.reportFileTransfer.process.RouteFileEvent;
import com.tch.reportFileTransfer.process.RoutePriority;
import com.tch.reportFileTransfer.repository.ParticipantRouteConfigRepository;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@Service
public class WatcherManager {

    private static final Logger log = LoggerFactory.getLogger(WatcherManager.class);

    private final ExecutorService watcherExecutor =
            Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "file-watcher");
                t.setDaemon(true);
                return t;
            });

    /**
     * Dispatcher thread counts per priority tier.
     *
     * P1/P2 get the most threads — they need to drain fast.
     * P5/P6 get fewer — they should yield to higher priorities.
     * Total = 9 threads, which matches the fileProcessorExecutor pool size.
     */
    private static final Map<RoutePriority, Integer> DISPATCHER_THREADS =
            Map.of(
                    RoutePriority.P1_CRITICAL,   3,
                    RoutePriority.P2_HIGH,       2,
                    RoutePriority.P3_STANDARD,   2,
                    RoutePriority.P4_LOW,        1,
                    RoutePriority.P5_BATCH,      1,
                    RoutePriority.P6_BACKGROUND, 1
            );

    private final ExecutorService dispatcherExecutor =
            Executors.newFixedThreadPool(
                    DISPATCHER_THREADS.values().stream().mapToInt(i -> i).sum(),
                    r -> {
                        Thread t = new Thread(r);
                        t.setName("dispatcher-" + t.getId());
                        t.setDaemon(true);
                        return t;
                    });

    private final ParticipantRouteConfigRepository routeRepo;
    private final FileEventProcessor processor;
    private final PriorityEventQueues priorityQueues;
    private MeterRegistry meterRegistry;

    private WatchService watchService;
    private volatile boolean running = false;
    private volatile CountDownLatch bootstrapLatch = new CountDownLatch(1);

    private final Map<Path, ParticipantRouteConfigEntity> routeMap =
            new ConcurrentHashMap<>();

    public WatcherManager(ParticipantRouteConfigRepository routeRepo,
                          FileEventProcessor processor,
                          MeterRegistry meterRegistry,
                          PriorityEventQueues priorityEventQueues) {
        this.routeRepo = routeRepo;
        this.processor = processor;
        this.meterRegistry = meterRegistry;
        this.priorityQueues = priorityEventQueues;
    }

    // ════════════════════════════════════════════════════════════════════════
    // START / STOP
    // ════════════════════════════════════════════════════════════════════════

    public synchronized void start() throws IOException {
        if (running) return;

        watchService = FileSystems.getDefault().newWatchService();
        registerActiveRoutes();
        running = true;

        // 1. Start priority-tiered dispatchers — they block on bootstrapLatch
        startDispatchers();

        // 2. Enqueue all existing files in strict P1→P6 order
        bootstrapExistingFiles();

        // 3. Release dispatchers — full P1 batch is in queue before P6 starts
        bootstrapLatch.countDown();
        log.info("Bootstrap complete — dispatchers released");

        // 4. Start watch loop for new arrivals
        watcherExecutor.submit(this::watchLoop);

        log.info("WatcherManager started");
    }

    public synchronized void stop() throws IOException {
        running = false;
        if (watchService != null) watchService.close();
        bootstrapLatch = new CountDownLatch(1);
        log.info("WatcherManager stopped");
    }

    public boolean isRunning() { return running; }

    // ════════════════════════════════════════════════════════════════════════
    // REGISTER DIRECTORIES
    // ════════════════════════════════════════════════════════════════════════

    private void registerActiveRoutes() {
        // fetchAllActiveRoutes() uses JOIN FETCH — participant is fully loaded
        routeRepo.fetchAllActiveRoutes().forEach(route -> {
            try {
                Path dir = Paths.get(route.getSourceDirectory())
                        .toAbsolutePath().normalize();
                if (!Files.exists(dir)) {
                    log.warn("Source dir does not exist, skipping: {}", dir);
                    return;
                }
                dir.register(watchService, ENTRY_CREATE, ENTRY_MODIFY);
                routeMap.put(dir, route);
                log.debug("Registered route={} priority={} src={}",
                        route.getConfigName(), route.getPriority(),
                        route.getSourceDirectory());
            } catch (Exception e) {
                log.error("Failed to register route {}", route.getConfigName(), e);
            }
        });
        log.info("Registered {} active route directories", routeMap.size());
    }

    // ════════════════════════════════════════════════════════════════════════
    // BOOTSTRAP — enqueue existing files in strict P1→P6 order
    // ════════════════════════════════════════════════════════════════════════

    private void bootstrapExistingFiles() {
        List<Map.Entry<Path, ParticipantRouteConfigEntity>> sorted =
                routeMap.entrySet().stream()
                        .sorted(Comparator.comparingInt(
                                e -> mapToRoutePriority(e.getValue().getPriority()).ordinal()))
                        .collect(Collectors.toList());

        int total = 0;
        for (Map.Entry<Path, ParticipantRouteConfigEntity> entry : sorted) {
            Path dir = entry.getKey();
            ParticipantRouteConfigEntity route = entry.getValue();
            RoutePriority rp = mapToRoutePriority(route.getPriority());

            try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
                for (Path file : stream) {
                    if (Files.isDirectory(file)) continue;
                    if (file.getFileName().toString().endsWith(".done")) continue;
                    priorityQueues.enqueue(rp, new RouteFileEvent(file, route),
                            meterRegistry);
                    total++;
                }
            } catch (Exception e) {
                log.error("Error scanning {}", dir, e);
            }
        }
        log.info("Bootstrap enqueued {} files in priority order", total);
    }

    // ════════════════════════════════════════════════════════════════════════
    // DISPATCHERS — tiered by priority, each yields to higher tiers
    // ════════════════════════════════════════════════════════════════════════

    private void startDispatchers() {
        DISPATCHER_THREADS.forEach((priority, count) -> {
            for (int i = 0; i < count; i++) {
                dispatcherExecutor.submit(() -> dispatchLoop(priority));
            }
        });
        log.info("Started {} dispatcher threads across {} priority tiers",
                DISPATCHER_THREADS.values().stream().mapToInt(i -> i).sum(),
                DISPATCHER_THREADS.size());
    }

    private void dispatchLoop(RoutePriority assignedPriority) {
        Thread.currentThread().setName("dispatch-" + assignedPriority.name()
                + "-" + Thread.currentThread().getId());

        log.info("Dispatcher {} waiting for bootstrap...",
                Thread.currentThread().getName());
        try {
            bootstrapLatch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        log.info("Dispatcher {} started", Thread.currentThread().getName());

        while (running) {
            try {
                // Pass assignedPriority so takeNext() yields when higher work exists
                RouteFileEvent event = priorityQueues.takeNext(assignedPriority);

                log.debug("Dispatching [assigned={}] [actual={}] {}",
                        assignedPriority,
                        event.getRoute().getPriority(),
                        event.getFile().getFileName());

                processor.process(event);

            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.error("Dispatch error [{}]", assignedPriority, e);
            }
        }
        log.info("Dispatcher {} stopped", Thread.currentThread().getName());
    }

    // ════════════════════════════════════════════════════════════════════════
    // WATCH LOOP
    // ════════════════════════════════════════════════════════════════════════

    private void watchLoop() {
        log.info("Watch loop started on {}", Thread.currentThread().getName());
        while (running) {
            try {
                WatchKey key = watchService.take();
                Path dir = (Path) key.watchable();
                ParticipantRouteConfigEntity route = routeMap.get(dir);

                if (route == null) { key.reset(); continue; }

                for (WatchEvent<?> event : key.pollEvents()) {
                    if (event.kind() != ENTRY_CREATE) continue;
                    Path file = dir.resolve((Path) event.context());
                    if (file.getFileName().toString().endsWith(".done")) continue;
                    if (Files.isDirectory(file)) continue;

                    RoutePriority rp = mapToRoutePriority(route.getPriority());
                    priorityQueues.enqueue(rp, new RouteFileEvent(file, route),
                            meterRegistry);
                    log.debug("Watch enqueued [{}] {}", rp, file.getFileName());
                }
                key.reset();
            } catch (Exception e) {
                if (running) log.error("Watcher error", e);
            }
        }
        log.info("Watch loop stopped");
    }

    // ════════════════════════════════════════════════════════════════════════
    // ON-DEMAND SCAN
    // ════════════════════════════════════════════════════════════════════════

    public void scanAndEnqueue(ParticipantRouteConfigEntity route) {
        Path dir = Paths.get(route.getSourceDirectory());
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path file : stream) {
                if (Files.isRegularFile(file)
                        && !file.getFileName().toString().endsWith(".done")) {
                    priorityQueues.enqueue(
                            mapToRoutePriority(route.getPriority()),
                            new RouteFileEvent(file, route),
                            meterRegistry);
                }
            }
        } catch (IOException e) {
            log.error("On-demand scan failed for {}", route.getConfigName(), e);
        }
    }

    // ════════════════════════════════════════════════════════════════════════
    // HELPERS
    // ════════════════════════════════════════════════════════════════════════

    public MeterRegistry getMeterRegistry() { return meterRegistry; }
    public void setMeterRegistry(MeterRegistry m) { this.meterRegistry = m; }

    private static RoutePriority mapToRoutePriority(String priority) {
        if (priority == null) return RoutePriority.P3_STANDARD;
        switch (priority.trim().toUpperCase()) {
            case "1": case "P1": case "P1_CRITICAL":   return RoutePriority.P1_CRITICAL;
            case "2": case "P2": case "P2_HIGH":        return RoutePriority.P2_HIGH;
            case "3": case "P3": case "P3_STANDARD":    return RoutePriority.P3_STANDARD;
            case "4": case "P4": case "P4_LOW":         return RoutePriority.P4_LOW;
            case "5": case "P5": case "P5_BATCH":       return RoutePriority.P5_BATCH;
            case "6": case "P6": case "P6_BACKGROUND":  return RoutePriority.P6_BACKGROUND;
            default: return RoutePriority.P3_STANDARD;
        }
    }
}