package com.tch.reportFileTransfer.service;

import com.tch.reportFileTransfer.entity.ParticipantRouteConfigEntity;
import com.tch.reportFileTransfer.process.*;
import com.tch.reportFileTransfer.repository.ParticipantRouteConfigRepository;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.*;
import java.util.Map;
import java.util.concurrent.*;

import static java.nio.file.StandardWatchEventKinds.ENTRY_CREATE;
import static java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY;

@Service
//@Slf4j
public class WatcherManager {
    private final ExecutorService watcherExecutor =
            Executors.newSingleThreadExecutor();

    /*private final ExecutorService dispatcherExecutor =
            Executors.newFixedThreadPool(4);*/

    private final ExecutorService dispatcherExecutor = Executors.newFixedThreadPool(8, r -> {
        Thread t = new Thread(r);
        t.setName("dispatcher-" + t.getId());
        return t;
    });

    private final ParticipantRouteConfigRepository routeRepo;
    private final FileEventProcessor processor;
    private WatchService watchService;
    private volatile boolean running = false;

    private final Map<Path, ParticipantRouteConfigEntity> routeMap =
            new ConcurrentHashMap<>();

    private MeterRegistry meterRegistry = new SimpleMeterRegistry();
    PriorityEventQueues priorityQueues;
    private static final Logger log = LoggerFactory.getLogger(WatcherManager.class);

    public WatcherManager(ParticipantRouteConfigRepository routeRepo,
                          FileEventProcessor processor,
                          MeterRegistry meterRegistry,
                          PriorityEventQueues priorityEventQueues) {
        this.routeRepo = routeRepo;
        this.processor = processor;
        this.meterRegistry = meterRegistry;
        this.priorityQueues = priorityEventQueues;
        log.info("Watcher Maanger PriorityEventQueues instance = {}",
                System.identityHashCode(priorityQueues));
    }

    public MeterRegistry getMeterRegistry() {
        return meterRegistry;
    }

    public void setMeterRegistry(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    /*private void onFileDetected(Path file, ParticipantRouteConfigEntity route) {
        priorityQueues.enqueue(
                route.getPriority(),
                new RouteFileEvent(file, route.getId()),
                this.getMeterRegistry()
        );
    }*/

    // ---------------- START / STOP ----------------
    public synchronized void start() throws IOException {
        if (running) return;

        watchService = FileSystems.getDefault().newWatchService();
        registerActiveRoutes();

        running = true;

        // enqueue files already present
        bootstrapExistingFiles();

        watcherExecutor.submit(this::watchLoop);

        /*for (int i = 0; i < 4; i++) {
            dispatcherExecutor.submit(this::dispatchLoop);
        }*/
        startDispatchers();

        log.info("WatcherManager started with 1 watcher and multiple (8) dispatchers (DB driven)");
    }

    @PostConstruct
    public void startDispatchers() {
        startDispatch(RoutePriority.P1_CRITICAL, 2);
        startDispatch(RoutePriority.P2_HIGH, 2);
        startDispatch(RoutePriority.P3_STANDARD, 2);
        startDispatch(RoutePriority.P4_LOW, 1);
        startDispatch(RoutePriority.P5_BATCH, 1);
        startDispatch(RoutePriority.P6_BACKGROUND, 1);
    }

    private void startDispatch(RoutePriority priority, int threads) {
        log.info("Starting {} dispatcher threads for {}", threads, priority);
        for (int i = 0; i < threads; i++) {
            dispatcherExecutor.submit(() -> dispatchLoop(priority));
        }
    }

    public synchronized void stop() throws IOException {
        running = false;
        if (watchService != null) watchService.close();
        log.info("Watcher stopped");
    }

    // ---------------- REGISTER DIRECTORIES ----------------
    private void registerActiveRoutes() {

        routeRepo.findAllByActiveTrueAndParticipantActiveTrue().forEach(route -> {
            try {
                Path dir = Paths.get(route.getSourceDirectory()).toAbsolutePath().normalize();
                if (!Files.exists(dir)) {
                    throw new IllegalStateException("Directory does not exist: " + dir);
                }
                //Files.createDirectories(dir);

                dir.register(watchService, ENTRY_CREATE, ENTRY_MODIFY);
                routeMap.put(dir, route);

                log.info("Registered route {} group={} priority={} execType={} execAfter={} src={} dest={} active={}",
                        route.getConfigName(),
                        route.getRouteGroup(),
                        route.getPriority(),
                        route.getExecutionType(),
                        route.getExecutionTime(),
                        route.getSourceDirectory(),
                        route.getDestinationDirectory(),
                        route.isActive());

            } catch (Exception e) {
                log.error("Failed to register route {}", route.getConfigName(), e);
            }
        });
    }

    private void bootstrapExistingFiles() {
        routeMap.forEach((dir, route) -> {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
                for (Path file : stream) {
                    if (!Files.isDirectory(file) && !file.getFileName().toString().endsWith(".done")) {
                        log.info("Bootstrapping existing file {} for route {} - {}", file, route.getConfigName(), file.getFileName());
                        priorityQueues.enqueue(RoutePriority.valueOf(route.getPriority()), new RouteFileEvent(file, route), getMeterRegistry());
                    }
                }
            } catch (Exception e) {
                log.error("Error scanning existing files in {}", dir, e);
            }
        });
    }

    // ---------------- WATCH LOOP ----------------
    private void watchLoop() {
        log.info("watch started with thread {}", Thread.currentThread().getName());
        while (running) {
            try {
                WatchKey key = watchService.take();
                Path dir = (Path) key.watchable();

                ParticipantRouteConfigEntity route = routeMap.get(dir);
                log.info("Processing route={}", route);
                if (route == null) {
                    key.reset();
                    continue;
                }

                for (WatchEvent<?> event : key.pollEvents()) {
                    log.info("Watcher event kind={} file={} for route={}",
                            event.kind(),
                            event.context(),
                            route.getConfigName());
                    if (event.kind() == ENTRY_CREATE) {
                        Path file = dir.resolve((Path) event.context());
                        priorityQueues.enqueue(RoutePriority.valueOf(route.getPriority()),new RouteFileEvent(file, route), getMeterRegistry());
                    }
                }
                key.reset();
            } catch (Exception e) {
                if (running) log.error("Watcher error", e);
            }
        }
    }

    /*private void dispatchLoop() {
        while (running) {
            try {
                log.info("dispatch started with thread {}", Thread.currentThread().getName());
                RouteFileEvent event = eventQueue.take();

                Clock clock = Clock.systemDefaultZone();
                log.info("Dispatching file {} for route {} - {} - {}",
                        event.getFile().getFileName(),
                        event.getRoute().getConfigName(), clock, Thread.currentThread().getName());
                if (!event.isExecutableNow(clock)) {
                    // Not ready → requeue with small delay
                    Thread.sleep(30_000);
                    log.info("Delaying file {} until {} for route {} - {}",
                            event.getFile().getFileName(),
                            event.getRoute().getExecuteAfter(),
                            event.getRoute().getConfigName(),
                            Thread.currentThread().getName());
                    eventQueue.put(event);
                    continue;
                }

                log.info("Calling processAsync file {} for route {} - {}",
                        event.getFile().getFileName(),
                        event.getRoute().getConfigName(),
                        Thread.currentThread().getName()
                );
                processor.processAsync(
                        event.getFile(),
                        event.getRoute().getId()
                );
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.error("Dispatch error", e);
            }
            log.info("dispatch loop ended for thread {}", Thread.currentThread().getName());
        }
    }*/

    private void dispatchLoop(RoutePriority priority) {
        Thread.currentThread().setName("dispatch-" + priority.name());
        //log.info("dispatch started with thread {}", Thread.currentThread().getName());
        log.info("Dispatcher thread {} STARTED for priority {}", Thread.currentThread().getName(), priority);

        while (running) {
            try {
                RouteFileEvent event = priorityQueues.take(priority);

                log.debug("Dispatching to process file {} for priority {}",
                        event.getFile(), priority);

                /*processor.processAsync(
                        event.getFile(),
                        event.getRoute().getId(),
                        event,
                        priorityQueues
                );*/
                processor.process(event);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                log.error("Dispatch error [{}]", priority, e);
            }
        }
    }

    public void scanAndEnqueue(ParticipantRouteConfigEntity route) {
        Path dir = Paths.get(route.getSourceDirectory());

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path file : stream) {
                if (Files.isRegularFile(file)) {
                    enqueue(file, route);
                }
            }
        } catch (IOException | InterruptedException e) {
            log.error("On-demand scan failed for {}", route.getConfigName(), e);
        }
    }

    private void enqueue(Path file, ParticipantRouteConfigEntity route) throws InterruptedException {
        priorityQueues.enqueue(RoutePriority.valueOf(route.getPriority()), new RouteFileEvent(file, route), getMeterRegistry());
    }

    public boolean isRunning() {
        return running;
    }

    public void setRunning(boolean running) {
        this.running = running;
    }
}
