package com.tch.reportFileTransfer.service;

import com.tch.reportFileTransfer.repository.ParticipantRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
//@RequiredArgsConstructor
//@Slf4j
public class ProcessedFilesCleanupService {

    private final ParticipantRepository participantRepository;
    private final ApiConfigService apiConfigService;

    public ProcessedFilesCleanupService(ParticipantRepository participantRepository, ApiConfigService apiConfigService) {
        this.participantRepository = participantRepository;
        this.apiConfigService = apiConfigService;
    }

    private static final Logger log = LoggerFactory.getLogger(ProcessedFilesCleanupService.class);

    @Scheduled(cron = "0 0 1 * * *") // every day at 1 AM
    public void cleanupProcessedFiles() {
        int retentionDays = apiConfigService.getInt(
                "DONE_FILE_RETENTION_DAYS", 10
        );

        Instant cutoff = Instant.now()
                .minus(retentionDays, ChronoUnit.DAYS);

        participantRepository.findByActiveTrue().forEach(participant ->
                participant.getRouteConfigs().forEach(route ->
                    {
                        deleteProcessedFiles(route.getSourceDirectory(), cutoff);
                        log.info("Cleaned up processed files for participant: {}, route: {}",
                                participant.getParticipantCode(), route.getConfigName());
                    }
                )
        );
    }

    private void deleteProcessedFiles(String dirPath, Instant cutoff) {
        Path dir = Paths.get(dirPath);

        if (!Files.exists(dir)) {
            return;
        }

        try (DirectoryStream<Path> stream =
                     Files.newDirectoryStream(dir, "*.done")) {

            for (Path file : stream) {
                Instant lastModified =
                        Files.getLastModifiedTime(file).toInstant();

                if (lastModified.isBefore(cutoff)) {
                    Files.delete(file);
                    log.info("Deleted old done file: {}", file);
                }
                else {
                    log.info("Retaining done file: {}", file);
                }
            }
        } catch (Exception e) {
            log.error("Failed cleaning .done files in {}", dirPath, e);
        }
    }
}
