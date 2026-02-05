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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.UUID;

@Service
//@Slf4j
//@EnableAsync
public class OldFileEventProcessor {

    private final ParticipantRouteConfigRepository routeRepo;
    private final FileTransferAuditRepository auditRepo;
    private final ChecksumService checksumService;

    //private final MeterRegistry meterRegistry;

    private Timer.Sample sample = null;

    private RouteFileEvent event;

    private PriorityEventQueues priorityEventQueues;

    private static final Logger log = LoggerFactory.getLogger(OldFileEventProcessor.class);

    @Value("${app.transfer.target-dir:transferred}")
    private String targetRoot;

    @Autowired
    private ApiConfigService appConfigService;

    private final MeterRegistry meterRegistry;

    public OldFileEventProcessor(ParticipantRouteConfigRepository routeRepo, FileTransferAuditRepository auditRepo,
                                 PriorityEventQueues priorityEventQueues,
                                 ChecksumService checksumService,
                                 MeterRegistry meterRegistry) {
        this.auditRepo = auditRepo;
        this.checksumService = checksumService;
        this.meterRegistry = meterRegistry;
        this.routeRepo = routeRepo;
        this.priorityEventQueues = priorityEventQueues;
    }

    @Async("fileProcessorExecutor")
    @Transactional
    public void processAsync(Path file,  UUID routeId, RouteFileEvent event, PriorityEventQueues priorityEventQueues) throws IOException {
        try {
            this.event = event;
            this.priorityEventQueues = priorityEventQueues;

            ParticipantRouteConfigEntity routeConfig =
                    routeRepo.findById(routeId).orElseThrow();
            String participant = routeConfig.getParticipant().getParticipantName();
            log.info("Processing participant {} - {} on thread {}", participant, file,
                    Thread.currentThread().getName());
            String checksum = checksumService.sha256(file);

            if (auditRepo.findByChecksum(checksum).isPresent()) {
                log.info("Duplicate file ignored: {}", file);
                return;
            }

            // ---- METRIC ----
            meterRegistry.counter(
                    "files.detected",
                    "participant", participant
            ).increment();

            boolean dryRun = appConfigService.isDryRunEnabled();

            sample = Timer.start(meterRegistry);

            FileTransferAuditEntity audit = new FileTransferAuditEntity();
            audit.setParticipantId(routeConfig.getParticipant().getId());
            audit.setFileName(file.getFileName().toString());
            audit.setFilePath(file.toString());
            audit.setChecksum(checksum);
            audit.setCreatedAt(Instant.now());
            audit.setStatus(FileTransferAuditEntity.Status.RECEIVED);
            auditRepo.save(audit);

            Path targetDir = Paths.get(event.getRoute().getDestinationDirectory(), participant);
            if (Files.notExists(targetDir)) {
                log.error("Target directory does not exist and could not be created: {}", targetDir);
            }
            //Path targetDir = Paths.get(targetRoot, participant);
            //Files.createDirectories(targetDir);

            Path targetFile = targetDir.resolve(file.getFileName());
            if (!dryRun) {
                audit.setDryRun(true);
                //move the files from source to destination
                //Files.move(file, targetFile, StandardCopyOption.REPLACE_EXISTING);

                if (Files.isDirectory(file)) {
                    log.debug("Skipping directory {}", file);
                    return;
                }

                if (file.getFileName().toString().endsWith(".done")) {
                    log.debug("Skipping done file {}", file);
                    return;
                }

                log.info("Transferring file {} to {}",
                        file,
                        targetFile);
                //copy file from src to dest
                Files.copy(file, targetFile, StandardCopyOption.REPLACE_EXISTING);

                // Rename source file to .done
                Path doneFile = file.resolveSibling(file.getFileName().toString() + ".done");

                log.info("Moving source file {} to {}",
                        file,
                        doneFile);
                Files.move(file, doneFile, StandardCopyOption.ATOMIC_MOVE);
            }

            audit.setProcessedAt(Instant.now());
            audit.setStatus(FileTransferAuditEntity.Status.PROCESSED);
            auditRepo.save(audit);

            meterRegistry.counter(
                    "files.processed.success",
                    "participant", participant
            ).increment();

            //log.info("Transferred file {} -> {}", file, targetFile);
            log.info("{} processed file {} for route {}",
                    dryRun ? "[DRY-RUN]" : "",
                    file.getFileName(),
                    routeConfig.getConfigName());

        } catch (Exception e) {
            PriorityEventQueues priorityQueues = this.priorityEventQueues;
            ParticipantRouteConfigEntity routeConfig =
                    routeRepo.findById(routeId).orElseThrow();
            FileTransferAuditEntity fileTransferaudit = auditRepo.findById(routeConfig.getParticipant().getId())
                    .orElseThrow();

            int maxRetries =
                    appConfigService.getInt("MAX_RETRIES", 3);
            boolean dlqEnabled =
                    appConfigService.getBoolean("DLQ_ENABLED", true);

            if (event.getAttempt() < maxRetries) {
                this.event.nextAttempt();

                fileTransferaudit.setStatus(FileTransferAuditEntity.Status.RETRYING);

                backoff(event.getAttempt());

                priorityQueues.enqueue(RoutePriority.valueOf(routeConfig.getPriority()), event,  this.meterRegistry);

            } else {
                if (dlqEnabled) {
                    moveToDlq(event.getFile(), event.getRoute());
                    fileTransferaudit.setStatus(FileTransferAuditEntity.Status.DLQ);
                } else {
                    fileTransferaudit.setStatus(FileTransferAuditEntity.Status.FAILED);
                }
            }

            log.error("File processing failed: {}", file, e);

            auditRepo.findById(fileTransferaudit.getId()).ifPresent(audit -> {
                audit.setStatus(FileTransferAuditEntity.Status.FAILED);
                audit.setErrorMessage(e.getMessage());
                auditRepo.save(audit);
            });

            meterRegistry.counter(
                    "files.processed.failed",
                    "participant", routeConfig.getParticipant().getParticipantName()
            ).increment();
        } finally {
            ParticipantRouteConfigEntity routeConfig =
                    routeRepo.findById(routeId).orElseThrow();
                sample.stop(
                        Timer.builder("file.processing.time")
                                .tag("participant", routeConfig.getParticipant().getParticipantName())
                                .register(meterRegistry)
                );
        }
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
                appConfigService.getString(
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

