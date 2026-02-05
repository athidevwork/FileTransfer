package com.tch.reportFileTransfer.repository;

import com.tch.reportFileTransfer.entity.FileTransferAuditEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface FileTransferAuditRepository extends JpaRepository<FileTransferAuditEntity, UUID> {
    Optional<FileTransferAuditEntity> findByChecksum(String checksum);
}
