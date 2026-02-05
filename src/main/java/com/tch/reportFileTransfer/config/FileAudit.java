package com.tch.reportFileTransfer.config;

import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;

public class FileAudit {
    private UUID id;
    private Path filePath;
    private Instant detectedAt;
    private String status; // RECEIVED, PROCESSED, FAILED

    public FileAudit(UUID id, Path filePath, Instant detectedAt, String status) {
        this.id = id;
        this.filePath = filePath;
        this.detectedAt = detectedAt;
        this.status = status;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Path getFilePath() {
        return filePath;
    }

    public void setFilePath(Path filePath) {
        this.filePath = filePath;
    }

    public Instant getDetectedAt() {
        return detectedAt;
    }

    public void setDetectedAt(Instant detectedAt) {
        this.detectedAt = detectedAt;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
