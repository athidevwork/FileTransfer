package com.tch.reportFileTransfer.process;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.tch.reportFileTransfer.entity.FileTransferAuditEntity;
import com.tch.reportFileTransfer.entity.ParticipantRouteConfigEntity;
import com.tch.reportFileTransfer.repository.FileTransferAuditRepository;
import com.tch.reportFileTransfer.repository.ParticipantRouteConfigRepository;
import com.tch.reportFileTransfer.service.ApiConfigService;
import com.tch.reportFileTransfer.service.AuditService;
import com.tch.reportFileTransfer.service.ChecksumService;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

@Service
public class FileEventProcessor {

    private static final Logger log = LoggerFactory.getLogger(FileEventProcessor.class);

    private final ParticipantRouteConfigRepository routeRepo;
    private final FileTransferAuditRepository auditRepo;
    private final PriorityEventQueues priorityQueues;
    private final ApiConfigService apiConfigService;
    private final ChecksumService checksumService;
    private final MeterRegistry meterRegistry;
    private final AuditService auditService;   // injected — fixes self-invocation bug

    private final RouteLoader routeLoader;

    private Timer.Sample sample = null;

    public FileEventProcessor(
            ParticipantRouteConfigRepository routeRepo,
            FileTransferAuditRepository auditRepo,
            PriorityEventQueues priorityQueues,
            ApiConfigService apiConfigService,
            ChecksumService checksumService,
            MeterRegistry meterRegistry,
            AuditService auditService, RouteLoader routeLoader) {

        this.routeRepo = routeRepo;
        this.auditRepo = auditRepo;
        this.priorityQueues = priorityQueues;
        this.apiConfigService = apiConfigService;
        this.checksumService = checksumService;
        this.meterRegistry = meterRegistry;
        this.auditService = auditService;
        this.routeLoader = routeLoader;
    }

    /**
     * Called only by dispatchers in WatcherManager.
     * @Async runs this on the fileProcessorExecutor thread pool.
     * NO @Transactional here — transaction is managed per-operation
     * inside AuditService to avoid async thread context issues.
     */
    @Async("fileProcessorExecutor")
    public void process(RouteFileEvent event) throws IOException {
        // Capture start time immediately — used for audit createdAt
        Instant startedAt = Instant.now();

        int maxRetries = apiConfigService.getInt("MAX_RETRIES", 3);
        boolean dlqEnabled = apiConfigService.getBoolean("DLQ_ENABLED", true);

        ParticipantRouteConfigEntity route = routeLoader.loadWithParticipant(event.getRouteConfigId());

        /*ParticipantRouteConfigEntity route =
                routeRepo.findAllActiveWithParticipant(event.getRouteConfigId())
                        .orElseThrow(() -> new IllegalStateException(
                                "Route not found: " + event.getRouteConfigId()));*/

        String participant = route.getParticipant().getParticipantName();
        log.info("Processing participant={} file={} thread={}",
                participant, event.getFile(), Thread.currentThread().getName());

        try {
            Path filePath = event.getFile();

            // Skip .done files — created by our own rename after processing
            if (filePath.toString().endsWith(".done")) {
                log.debug("Skipping .done file: {}", filePath);
                return;
            }

            // Guard: file may have been moved/deleted between enqueue and dispatch
            if (!Files.exists(filePath)) {
                log.warn("File no longer exists, skipping: {}", filePath);
                return;
            }

            log.info("Processing file={} route={} attempt={}",
                    filePath, route.getConfigName(), event.getAttempt());

            String checksum = checksumService.sha256(filePath);

            // Duplicate detection — real checksum, not path string
            if (auditRepo.findByChecksum(checksum).isPresent()) {
                log.info("Duplicate file ignored (checksum match): {}", filePath);
                return;
            }

            meterRegistry.counter("files.detected", "participant", participant).increment();
            sample = Timer.start(meterRegistry);

            boolean dryRun = apiConfigService.isDryRunEnabled();

            Path destFile = null;
            if (!dryRun) {
                destFile = processFileWithReturn(filePath, route);
            }

            // Audit via separate bean — REQUIRES_NEW transaction fires correctly
            auditService.record(event, route,
                    FileTransferAuditEntity.Status.SUCCESS,
                    null, destFile, checksum, startedAt);

            log.info("{} processed file={} route={}",
                    dryRun ? "[DRY-RUN]" : "",
                    filePath,
                    route.getConfigName());

        } catch (Exception ex) {
            log.error("File processing failed file={} route={} attempt={}",
                    event.getFile(), route.getConfigName(), event.getAttempt(), ex);

            if (event.getAttempt() < maxRetries) {
                event.nextAttempt();
                auditService.record(event, route,
                        FileTransferAuditEntity.Status.RETRYING,
                        ex.getMessage(), null, null, startedAt);

                backoff(event.getAttempt());

                priorityQueues.enqueue(
                        RoutePriority.valueOf(route.getPriority()),
                        event,
                        meterRegistry);
            } else {
                log.info("Max retries reached, moving to DLQ...");
                if (dlqEnabled) {
                    moveToDlq(event.getFile(), route);
                    auditService.record(event, route,
                            FileTransferAuditEntity.Status.DLQ,
                            ex.getMessage(), null, null, startedAt);
                } else {
                    auditService.record(event, route,
                            FileTransferAuditEntity.Status.FAILED,
                            ex.getMessage(), null, null, startedAt);
                }
            }
        }
    }

    // ── File operations ───────────────────────────────────────────────────────

    private Path processFileWithReturn(Path file,
                                       ParticipantRouteConfigEntity route)
            throws IOException {

        if (Files.isDirectory(file)) {
            log.debug("Skipping directory: {}", file);
            return null;
        }
        if (file.getFileName().toString().endsWith(".done")) {
            log.debug("Skipping .done file: {}", file);
            return null;
        }

        Path destDir = Paths.get(route.getDestinationDirectory());
        Files.createDirectories(destDir);

        String targetFileName = resolveTargetFileName(file, route);
        Path destFile = destDir.resolve(targetFileName);

        log.info("Copying {} → {}", file, destFile);
        Files.copy(file, destFile, StandardCopyOption.REPLACE_EXISTING);

        Path doneFile = file.resolveSibling(file.getFileName() + ".done");
        log.info("Renaming source {} → {}", file, doneFile);
        Files.move(file, doneFile, StandardCopyOption.REPLACE_EXISTING);

        return destFile;
    }

    private String resolveTargetFileName(Path sourceFile,
                                         ParticipantRouteConfigEntity route) {
        String originalName = sourceFile.getFileName().toString();

        if (!route.isStripVersion()) return originalName;

        if (route.getDestFilePattern() == null ||
                route.getDestFilePattern().isBlank()) return originalName;

        return route.getDestFilePattern().trim();
    }

    // ── Retry / DLQ helpers ───────────────────────────────────────────────────

    private void backoff(int attempt) {
        try {
            Thread.sleep(1000L * attempt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void moveToDlq(Path file, ParticipantRouteConfigEntity route)
            throws IOException {

        Path dlqBase = Paths.get(
                apiConfigService.getString("DLQ_BASE_DIR", "/dlq"));

        Path dlqDir = dlqBase
                .resolve(route.getParticipant().getParticipantCode())
                .resolve(route.getConfigName());

        Files.createDirectories(dlqDir);
        Files.move(file, dlqDir.resolve(file.getFileName()),
                StandardCopyOption.REPLACE_EXISTING);
    }

    // ── Scheduling helpers (kept for future use) ──────────────────────────────

    private boolean isExecutionWindow(LocalTime scheduledTime) {
        LocalTime now = LocalTime.now();
        return !now.isBefore(scheduledTime) &&
                now.isBefore(scheduledTime.plusMinutes(1));
    }

    private Instant computeNextExecutionTime(LocalTime executionTime) {
        LocalDate today = LocalDate.now();
        LocalDateTime scheduledToday = LocalDateTime.of(today, executionTime);
        if (scheduledToday.isAfter(LocalDateTime.now())) {
            return scheduledToday.atZone(ZoneId.systemDefault()).toInstant();
        }
        return scheduledToday.plusDays(1)
                .atZone(ZoneId.systemDefault()).toInstant();
    }
}