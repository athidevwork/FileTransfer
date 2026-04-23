package com.tch.reportFileTransfer.service;

import com.tch.reportFileTransfer.entity.FileTransferAuditEntity;
import com.tch.reportFileTransfer.entity.ParticipantRouteConfigEntity;
import com.tch.reportFileTransfer.process.RouteFileEvent;
import com.tch.reportFileTransfer.repository.FileTransferAuditRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.time.Instant;

@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final FileTransferAuditRepository auditRepo;

    public AuditService(FileTransferAuditRepository auditRepo) {
        this.auditRepo = auditRepo;
    }

    /**
     * Saves an audit record in its own independent transaction.
     *
     * REQUIRES_NEW is critical here — this method is called from an @Async
     * thread (FileEventProcessor.process) which has no transaction context.
     * Without REQUIRES_NEW, auditRepo.save() writes to an uncommitted session
     * that is silently discarded when the thread finishes.
     *
     * Because this is a call to a separate Spring bean (not this.auditWithDest()),
     * the Spring proxy intercepts the call and the @Transactional actually fires.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(RouteFileEvent event,
                       ParticipantRouteConfigEntity route,
                       FileTransferAuditEntity.Status status,
                       String errorMessage,
                       Path destFile,
                       String checksum,
                       Instant startedAt) {

        log.debug("Saving audit: file={} status={} thread={}",
                event.getFile().getFileName(),
                status,
                Thread.currentThread().getName());

        FileTransferAuditEntity audit = new FileTransferAuditEntity();
        audit.setParticipantId(route.getParticipant().getId());
        audit.setFileName(event.getFile().getFileName().toString());
        audit.setFilePath(event.getFile().toString());
        audit.setAttempt(event.getAttempt());
        audit.setStatus(status);
        audit.setErrorMessage(errorMessage);
        audit.setCreatedAt(startedAt != null ? startedAt : Instant.now());
        audit.setProcessedAt(Instant.now());
        audit.setChecksum(checksum);

        if (destFile != null) {
            audit.setDestinationPath(destFile.toString());
        }

        try {
            auditRepo.save(audit);
            log.debug("Audit saved id={} file={} status={}",
                    audit.getId(),
                    event.getFile().getFileName(),
                    status);
        } catch (Exception ex) {
            // Log but don't rethrow — an audit failure should never
            // cause a file transfer to be retried or sent to DLQ
            log.error("Failed to save audit record for file={} status={}",
                    event.getFile().getFileName(), status, ex);
        }
    }
}