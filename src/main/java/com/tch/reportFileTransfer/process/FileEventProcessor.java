package com.tch.reportFileTransfer.process;

import com.tch.reportFileTransfer.entity.FileTransferAuditEntity;
import com.tch.reportFileTransfer.entity.ParticipantRouteConfigEntity;
import com.tch.reportFileTransfer.repository.FileTransferAuditRepository;
import com.tch.reportFileTransfer.repository.ParticipantRouteConfigRepository;
import com.tch.reportFileTransfer.service.ApiConfigService;
import com.tch.reportFileTransfer.service.ChecksumService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.*;

@Service
//@Slf4j
public class FileEventProcessor {

    private final ParticipantRouteConfigRepository routeRepo;
    private final FileTransferAuditRepository auditRepo;
    private final PriorityEventQueues priorityQueues;
    private final ApiConfigService apiConfigService;

    private final ChecksumService checksumService;

    private final MeterRegistry meterRegistry;

    private Timer.Sample sample = null;

    private static final Logger log = LoggerFactory.getLogger(FileEventProcessor.class);

    public FileEventProcessor(
            ParticipantRouteConfigRepository routeRepo,
            FileTransferAuditRepository auditRepo,
            PriorityEventQueues priorityQueues,
            ApiConfigService apiConfigService,
            ChecksumService checksumService,
            MeterRegistry meterRegistry) {

        this.routeRepo = routeRepo;
        this.auditRepo = auditRepo;
        this.priorityQueues = priorityQueues;
        this.apiConfigService = apiConfigService;
        this.checksumService = checksumService;
        this.meterRegistry = meterRegistry;
    }

    /**
     * CALLED ONLY BY Dispatcher
     */
    @Async("fileProcessorExecutor")
    @Transactional
    public void process(RouteFileEvent event) throws IOException {
        int maxRetries =
                apiConfigService.getInt("MAX_RETRIES", 3);
        boolean dlqEnabled =
                apiConfigService.getBoolean("DLQ_ENABLED", true);

        ParticipantRouteConfigEntity route =
                routeRepo.findById(event.getRouteConfigId())
                        .orElseThrow(() ->
                                new IllegalStateException(
                                        "Route not found " + event.getRouteConfigId()
                                ));
        String participant = route.getParticipant().getParticipantName();
        log.info("Processing participant {} - {} on thread {}", participant, event.getFile(),
                Thread.currentThread().getName());

        // -----------------------------
        // 1️⃣ Scheduled execution check
        // -----------------------------
        /*if (route.getExecutionTime() != null) {
            log.info("Route {} has scheduled execution at {}",
                    route.getConfigName(),
                    route.getExecutionTime());
            if (event.getScheduledAt() == null) {
                log.info("Deferring event until scheduled time for route {}",
                        route.getConfigName());
                Instant scheduledTime =
                        computeNextExecutionTime(route.getExecutionTime());

                event.deferUntil(scheduledTime);

                audit(event, route, FileTransferAuditEntity.Status.SCHEDULED,
                        "Deferred until " + scheduledTime);

                log.info("Event deferred until {} for route {}",
                        scheduledTime,
                        route.getConfigName());
                // Re-enqueue and EXIT
                priorityQueues.enqueue(RoutePriority.valueOf(route.getPriority()), event, meterRegistry);
                return;
            }

            if (event.isDeferred()) {
                log.info("Event is deferred until {} for route {}",
                        event.getScheduledAt(),
                        route.getConfigName());
                // Not time yet → requeue
                priorityQueues.enqueue(RoutePriority.valueOf(route.getPriority()), event, meterRegistry);
                return;
            }
        }*/

        try {
            log.info("Processing file={} route={} attempt={}",
                    event.getFile(),
                    route.getConfigName(),
                    event.getAttempt());

            //audit(event, route, FileTransferAuditEntity.Status.PROCESSING, null);

            String checksum = checksumService.sha256(event.getFile());

            if (auditRepo.findByChecksum(checksum).isPresent()) {
                log.info("Duplicate file ignored: {}", event.getFile());
                return;
            }

            // ---- METRIC ----
            meterRegistry.counter(
                    "files.detected",
                    "participant", participant
            ).increment();

            sample = Timer.start(meterRegistry);

            boolean dryRun = apiConfigService.isDryRunEnabled();

            if (!dryRun) {
                // ------------------------
                // FILE COPY + RENAME
                // ------------------------
                processFile(event.getFile(), route);
            }

            audit(event, route, FileTransferAuditEntity.Status.SUCCESS, null);

            log.info("{} processed file {} for route {}",
                    dryRun ? "[DRY-RUN]" : "",
                    event.getFile(),
                    route.getConfigName());
        } catch (Exception ex) {
            log.error("File processing failed file={} route={} attempt={}",
                    event.getFile(),
                    route.getConfigName(),
                    event.getAttempt(),
                    ex);

            if (event.getAttempt() < maxRetries) {
                event.nextAttempt();
                audit(event, route, FileTransferAuditEntity.Status.RETRYING, ex.getMessage());

                backoff(event.getAttempt());

                // RE-ENQUEUE (same priority)
                priorityQueues.enqueue(
                        RoutePriority.valueOf(route.getPriority()),
                        event,
                        meterRegistry
                );

            } else {
                log.info("Processing DLQ ...");
                if (dlqEnabled) {
                    moveToDlq(event.getFile(), route);
                    audit(event, route, FileTransferAuditEntity.Status.DLQ, ex.getMessage());
                } else {
                    audit(event, route, FileTransferAuditEntity.Status.FAILED, ex.getMessage());
                }
            }
        }
    }

    private String resolveTargetFileName(Path sourceFile,
                                         ParticipantRouteConfigEntity route) {

        String originalName = sourceFile.getFileName().toString();

        // If strip_version is disabled → keep original name
        if (!route.isStripVersion()) {
            return originalName;
        }

        // strip_version enabled but no destination pattern → fallback
        if (route.getDestFilePattern() == null ||
                route.getDestFilePattern().isBlank()) {
            return originalName;
        }

        // Use destination_pattern directly
        return route.getDestFilePattern().trim();
    }

    private Instant computeNextExecutionTime(LocalTime executionTime) {

        LocalDate today = LocalDate.now();
        LocalDateTime scheduledToday =
                LocalDateTime.of(today, executionTime);

        if (scheduledToday.isAfter(LocalDateTime.now())) {
            return scheduledToday.atZone(ZoneId.systemDefault()).toInstant();
        }

        // otherwise tomorrow
        return scheduledToday
                .plusDays(1)
                .atZone(ZoneId.systemDefault())
                .toInstant();
    }

    private void audit(RouteFileEvent event,
                       ParticipantRouteConfigEntity route,
                       FileTransferAuditEntity.Status status,
                       String errorMessage) {

        FileTransferAuditEntity audit = new FileTransferAuditEntity();

        audit.setParticipantId(route.getId());                     // UUID only
        audit.setParticipantId(
                route.getParticipant().getId()
        );
        audit.setFilePath(event.getFile().toString());
        audit.setFileName(event.getFile().getFileName().toString());
        audit.setAttempt(event.getAttempt());
        audit.setStatus(status);
        audit.setErrorMessage(errorMessage);
        audit.setCreatedAt(Instant.now());

        auditRepo.save(audit);
    }

    private void processFile(Path file,
                             ParticipantRouteConfigEntity route)
            throws IOException {

        if (Files.isDirectory(file)) {
            log.debug("Skipping directory {}", file);
            return;
        }

        if (file.getFileName().toString().endsWith(".done")) {
            log.debug("Skipping done file {}", file);
            return;
        }

        Path destDir = Paths.get(route.getDestinationDirectory());
        Files.createDirectories(destDir);

        String targetFileName =
                resolveTargetFileName(file, route);
        Path destFile = destDir.resolve(targetFileName);

        log.info("Transferring file {} to {}",
                file,
                destFile);
        // COPY
        Files.copy(file, destFile, StandardCopyOption.REPLACE_EXISTING);

        Path doneFile = file.resolveSibling(file.getFileName().toString() + ".done");
        log.info("Moving source file {} to {}",
                file,
                doneFile);
        // RENAME SOURCE → .done
        Files.move(file, doneFile, StandardCopyOption.REPLACE_EXISTING);
    }

    private void backoff(int attempt) {
        try {
            Thread.sleep(1000L * attempt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void moveToDlq(Path file,
                           ParticipantRouteConfigEntity route)
            throws IOException {

        Path dlqBase = Paths.get(
                apiConfigService.getString(
                        "DLQ_BASE_DIR", "/dlq")
        );

        Path dlqDir = dlqBase
                .resolve(route.getParticipant().getParticipantCode())
                .resolve(route.getConfigName());

        Files.createDirectories(dlqDir);

        Files.move(
                file,
                dlqDir.resolve(file.getFileName()),
                StandardCopyOption.REPLACE_EXISTING
        );
    }
}
