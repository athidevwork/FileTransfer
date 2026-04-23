package com.tch.reportFileTransfer.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "file_transfer_audit", indexes = {
        @Index(name = "idx_audit_checksum", columnList = "checksum", unique = true),
        @Index(name = "idx_audit_participant", columnList = "participantId")
})
public class FileTransferAuditEntity {

    @Id
    @GeneratedValue
    private UUID id;

    private UUID participantId;
    private String fileName;
    private String filePath;
    private String checksum;
    private int attempt;
    private Boolean dryRun;
    private Instant createdAt;
    private Instant processedAt;
    private String errorMessage;

    private String destinationPath;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getParticipantId() {
        return participantId;
    }

    public void setParticipantId(UUID participantId) {
        this.participantId = participantId;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getFilePath() {
        return filePath;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }

    public String getChecksum() {
        return checksum;
    }

    public void setChecksum(String checksum) {
        this.checksum = checksum;
    }

    public Boolean getDryRun() { return dryRun; }

    public void setDryRun(Boolean dryRun) { this.dryRun = dryRun; }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }

    public void setProcessedAt(Instant processedAt) {
        this.processedAt = processedAt;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public int getAttempt() {
        return attempt;
    }

    public void setAttempt(int attempt) {
        this.attempt = attempt;
    }

    @Enumerated(EnumType.STRING)
    private Status status;

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public String getDestinationPath() { return destinationPath; }
    public void setDestinationPath(String destinationPath) {
        this.destinationPath = destinationPath;
    }

    public enum Status {
        RECEIVED, PROCESSING, RETRYING, PROCESSED, FAILED, DLQ, SUCCESS, SCHEDULED
    }
}
