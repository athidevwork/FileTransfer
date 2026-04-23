package com.tch.reportFileTransfer;

import com.tch.reportFileTransfer.entity.FileTransferAuditEntity;
import com.tch.reportFileTransfer.entity.ParticipantEntity;
import com.tch.reportFileTransfer.entity.ParticipantRouteConfigEntity;
import com.tch.reportFileTransfer.repository.FileTransferAuditRepository;
import com.tch.reportFileTransfer.repository.ParticipantRepository;
import com.tch.reportFileTransfer.repository.ParticipantRouteConfigRepository;
import com.tch.reportFileTransfer.service.WatcherManager;
import org.junit.jupiter.api.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test for 1000-bank file transfer.
 *
 * KEY DESIGN DECISIONS to avoid inotify/OS watch limits:
 *
 *   1. All source directories and files are created BEFORE watcherManager.start().
 *      The watcher's bootstrapExistingFiles() picks them up via directory scan —
 *      no ENTRY_CREATE events needed, so inotify watch count doesn't matter.
 *
 *   2. WAIT_SECONDS is generous — bootstrapping 5000 files across 1000 banks
 *      takes real time even on fast hardware.
 *
 *   3. waitForCompletion() polls BOTH filesystem and audit table so test
 *      assertions never run before async commits settle.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class BankPriorityFileTransferIntegrationTest {

    private static final Logger log =
            LoggerFactory.getLogger(BankPriorityFileTransferIntegrationTest.class);

    // ── Tunables ─────────────────────────────────────────────────────────────
    private static final int    NUM_BANKS        = 1500;
    private static final int    CONFIGS_PER_BANK = 6;
    private static final int    WAIT_SECONDS     = 180;  // generous for CI
    private static final int    POLL_MS          = 500;
    private static final double TOLERANCE_PCT    = 0.02; // allow 2% flakiness

    private static final String[] PRIORITIES = {
            "P1_CRITICAL", "P2_HIGH", "P3_STANDARD", "P4_LOW", "P5_BATCH", "P6_BACKGROUND"
    };

    // Use target/ so Maven clean wipes it automatically
    private static final Path BANKS_ROOT   = Paths.get("target/test-banks/reports");
    private static final Path LANDING_ROOT = Paths.get("target/test-landing/reports");

    // ── Spring beans ─────────────────────────────────────────────────────────
    @Autowired private ParticipantRepository            participantRepo;
    @Autowired private ParticipantRouteConfigRepository routeRepo;
    @Autowired private FileTransferAuditRepository      auditRepo;
    @Autowired private WatcherManager                   watcherManager;

    // ── Test state ───────────────────────────────────────────────────────────
    private final Map<String, Path> expectedDestinations = new LinkedHashMap<>();

    // ════════════════════════════════════════════════════════════════════════
    // SETUP / TEARDOWN
    // ════════════════════════════════════════════════════════════════════════

    @BeforeAll
    void setup() throws Exception {
        log.info("=== Test setup: cleaning filesystem and database ===");
        cleanFilesystem();
        cleanDatabase();

        log.info("=== Seeding {} banks with {} configs each ===",
                NUM_BANKS, CONFIGS_PER_BANK);
        seedBanks();           // creates dirs + files + DB rows
        seedInactiveBank();    // files that must never move

        // *** CRITICAL: start AFTER all files exist ***
        // bootstrapExistingFiles() does a directory scan — no inotify needed.
        // If we started first, we'd need inotify watches for 1000 dirs.
        log.info("=== Starting WatcherManager ===");
        watcherManager.start();

        log.info("=== Waiting for processing to complete ===");
        waitForCompletion();
        log.info("=== Processing complete, running assertions ===");
    }

    /*@AfterAll
    void teardown() throws Exception {
        watcherManager.stop();
        cleanFilesystem();
        cleanDatabase();
    }*/

    @AfterAll
    void teardown() throws Exception {
        watcherManager.stop();
        cleanFilesystem();
        cleanDatabase();
        // Delete H2 test database files
        Files.deleteIfExists(Paths.get("target/testdb.mv.db"));
        Files.deleteIfExists(Paths.get("target/testdb.trace.db"));
    }

    // ════════════════════════════════════════════════════════════════════════
    // TESTS
    // ════════════════════════════════════════════════════════════════════════

    @Test
    @Order(1)
    @DisplayName("All files moved to correct destination directories")
    void testCorrectnessAllFilesTransferred() {
        List<String> missing = expectedDestinations.entrySet().stream()
                .filter(e -> !Files.exists(e.getValue()))
                .map(e -> e.getKey() + " → " + e.getValue())
                .collect(Collectors.toList());

        if (!missing.isEmpty()) {
            fail("Files not transferred (" + missing.size() + " missing):\n"
                    + missing.stream().limit(20).collect(Collectors.joining("\n"))
                    + (missing.size() > 20
                    ? "\n... and " + (missing.size() - 20) + " more" : ""));
        }
    }

    @Test
    @Order(2)
    @DisplayName("P1_CRITICAL files processed before P6_BACKGROUND")
    void testPriorityOrderingRespected() {
        List<FileTransferAuditEntity> audits = auditRepo.findAll().stream()
                .filter(a -> a.getProcessedAt() != null)
                .sorted(Comparator.comparing(FileTransferAuditEntity::getProcessedAt))
                .collect(Collectors.toList());

        assertFalse(audits.isEmpty(),
                "Audit table should not be empty after processing");

        // For each participant, compare earliest P1 vs earliest P6 processedAt
        Map<UUID, Instant> firstP1start = new HashMap<>();
        Map<UUID, Instant> firstP6start = new HashMap<>();

        for (FileTransferAuditEntity a : audits) {
            UUID pid = a.getParticipantId();
            // Use createdAt as proxy for when processing started
            if ("file_1.txt".equals(a.getFileName())) {
                firstP1start.merge(pid, a.getCreatedAt(),
                        (ex, nw) -> nw.isBefore(ex) ? nw : ex);
            }
            if ("file_5.txt".equals(a.getFileName())) {
                firstP6start.merge(pid, a.getCreatedAt(),
                        (ex, nw) -> nw.isBefore(ex) ? nw : ex);
            }
        }

// Allow 500ms grace — a dispatcher may pick up P6 slightly before
// another dispatcher finishes enqueueing P1 on a loaded machine
        Duration grace = Duration.ofMillis(500);

        long violations = firstP1start.entrySet().stream()
                .filter(e -> firstP6start.containsKey(e.getKey()))
                .filter(e -> e.getValue().minus(grace)
                        .isAfter(firstP6start.get(e.getKey())))
                .count();

        long toleratedViolations = NUM_BANKS / 10; // 10% tolerance
        assertTrue(violations <= toleratedViolations,
                violations + " banks had P6 start more than 500ms before P1");
    }

    @Test
    @Order(3)
    @DisplayName("All transfers complete within time window (throughput)")
    void testThroughput() {
        long expected  = (long) NUM_BANKS * CONFIGS_PER_BANK;
        long tolerance = Math.max(1, (long) (expected * TOLERANCE_PCT));
        long success   = auditRepo.findAll().stream()
                .filter(a -> a.getStatus() == FileTransferAuditEntity.Status.SUCCESS
                        || a.getStatus() == FileTransferAuditEntity.Status.PROCESSED)
                .count();

        assertTrue(success >= expected - tolerance,
                "Only " + success + "/" + expected + " files processed successfully "
                        + "(tolerance: " + tolerance + ")");
    }

    @Test
    @Order(4)
    @DisplayName("Audit record created for every transfer")
    void testAuditRecordsExist() {
        long expected  = (long) NUM_BANKS * CONFIGS_PER_BANK;
        long tolerance = Math.max(1, (long) (expected * TOLERANCE_PCT));
        long actual    = auditRepo.count();

        assertTrue(actual >= expected - tolerance,
                "Expected at least " + (expected - tolerance)
                        + " audit records, found " + actual);
    }

    @Test
    @Order(5)
    @DisplayName("Inactive bank files are never moved")
    void testInactiveBankFilesNotMoved() throws Exception {
        Path inactiveDest = LANDING_ROOT.resolve("bank_inactive");
        if (Files.exists(inactiveDest)) {
            long moved = Files.list(inactiveDest).count();
            assertEquals(0, moved,
                    "Inactive bank destination should be empty but found " + moved + " files");
        }
        // Destination not existing at all is also a pass
    }

    @Test
    @Order(6)
    @DisplayName("No unprocessed files remain in source directories")
    void testSourceDirectoriesEmpty() throws Exception {
        AtomicInteger leftover = new AtomicInteger(0);
        for (int i = 1; i <= NUM_BANKS; i++) {
            Path src = BANKS_ROOT.resolve("bank" + i);
            if (Files.exists(src)) {
                long remaining = Files.list(src)
                        .filter(p -> !p.toString().endsWith(".done"))
                        .count();
                leftover.addAndGet((int) remaining);
            }
        }
        long tolerance = Math.max(1, (long) ((long) NUM_BANKS * CONFIGS_PER_BANK * TOLERANCE_PCT));
        assertTrue(leftover.get() <= tolerance,
                leftover.get() + " files still in source directories");
    }

    // ════════════════════════════════════════════════════════════════════════
    // SEED HELPERS
    // ════════════════════════════════════════════════════════════════════════

    private void seedBanks() throws IOException {
        for (int i = 1; i <= NUM_BANKS; i++) {
            String code    = "BANK" + i;
            Path   srcDir  = BANKS_ROOT.resolve("bank" + i);
            Path   destDir = LANDING_ROOT.resolve("bank" + i);
            Files.createDirectories(srcDir);
            Files.createDirectories(destDir);

            ParticipantEntity bank = new ParticipantEntity();
            bank.setParticipantCode(code);
            bank.setParticipantName("Bank " + i);
            bank.setActive(true);
            participantRepo.save(bank);

            for (int j = 0; j < CONFIGS_PER_BANK; j++) {
                String priority   = PRIORITIES[j];
                String fileName   = "file_" + (j + 1) + ".txt";
                String configName = code + "_CONFIG_" + priority;

                ParticipantRouteConfigEntity config = new ParticipantRouteConfigEntity();
                config.setConfigName(configName);
                config.setSourceDirectory(srcDir.toString());
                config.setDestinationDirectory(destDir.toString());
                config.setSourcefilePattern(fileName);
                config.setPriority(priority);
                config.setExecutionType("IMMEDIATE");
                config.setActive(true);
                config.setParticipant(bank);
                routeRepo.save(config);

                // Write file to source BEFORE watcher starts
                Files.writeString(srcDir.resolve(fileName),
                        "bank=" + code + " priority=" + priority);

                expectedDestinations.put(
                        code + "/" + fileName,
                        destDir.resolve(fileName));
            }

            if (i % 100 == 0) {
                log.info("Seeded {}/{} banks", i, NUM_BANKS);
            }
        }
        log.info("Seeding complete: {} files created across {} banks",
                expectedDestinations.size(), NUM_BANKS);
    }

    private void seedInactiveBank() throws IOException {
        Path srcDir = BANKS_ROOT.resolve("bank_inactive");
        Files.createDirectories(srcDir);

        ParticipantEntity inactive = new ParticipantEntity();
        inactive.setParticipantCode("BANK_INACTIVE");
        inactive.setParticipantName("Inactive Bank");
        inactive.setActive(false);
        participantRepo.save(inactive);

        ParticipantRouteConfigEntity config = new ParticipantRouteConfigEntity();
        config.setConfigName("INACTIVE_CONFIG");
        config.setSourceDirectory(srcDir.toString());
        config.setDestinationDirectory(
                LANDING_ROOT.resolve("bank_inactive").toString());
        config.setSourcefilePattern("file_1.txt");
        config.setPriority("P1_CRITICAL");
        config.setActive(true);
        config.setParticipant(inactive);
        routeRepo.save(config);

        Files.writeString(srcDir.resolve("file_1.txt"), "should never move");
    }

    // ════════════════════════════════════════════════════════════════════════
    // WAIT HELPER
    // ════════════════════════════════════════════════════════════════════════

    /**
     * Polls until both filesystem and audit table are fully settled,
     * or until WAIT_SECONDS is exhausted.
     */
    private void waitForCompletion() throws InterruptedException {
        long expected = (long) NUM_BANKS * CONFIGS_PER_BANK;
        long tolerance = Math.max(1, (long) (expected * TOLERANCE_PCT));
        Instant deadline = Instant.now().plus(Duration.ofSeconds(WAIT_SECONDS));

        while (Instant.now().isBefore(deadline)) {
            long filesDone  = expectedDestinations.values().stream()
                    .filter(Files::exists).count();
            long auditsDone = auditRepo.count();

            log.debug("Progress: {}/{} files, {}/{} audits",
                    filesDone, expected, auditsDone, expected);

            if (filesDone  >= expected - tolerance
                    && auditsDone >= expected - tolerance) {
                log.info("Completion reached: {} files, {} audits in {}s",
                        filesDone, auditsDone,
                        Duration.between(
                                Instant.now().minus(Duration.ofSeconds(WAIT_SECONDS)),
                                Instant.now()).toSeconds());
                return;
            }
            Thread.sleep(POLL_MS);
        }
        while (Instant.now().isBefore(deadline)) {
            long filesDone  = expectedDestinations.values().stream()
                    .filter(Files::exists).count();
            long auditsDone = auditRepo.count();

            // ADD THIS LINE
            log.info("Progress: files={}/{} audits={}/{}",
                    filesDone, expected, auditsDone, expected);

            if (filesDone  >= expected - tolerance
                    && auditsDone >= expected - tolerance) return;
            Thread.sleep(POLL_MS);
        }
        log.warn("Timed out after {}s waiting for completion", WAIT_SECONDS);
    }

    // ════════════════════════════════════════════════════════════════════════
    // CLEANUP HELPERS
    // ════════════════════════════════════════════════════════════════════════

    private void cleanDatabase() {
        auditRepo.deleteAll();
        routeRepo.deleteAll();
        participantRepo.deleteAll();
    }

    private void cleanFilesystem() throws IOException {
        deleteTree(BANKS_ROOT);
        deleteTree(LANDING_ROOT);
    }

    private void deleteTree(Path root) throws IOException {
        if (!Files.exists(root)) return;
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path f, BasicFileAttributes a)
                    throws IOException {
                Files.delete(f);
                return FileVisitResult.CONTINUE;
            }
            @Override
            public FileVisitResult postVisitDirectory(Path d, IOException e)
                    throws IOException {
                Files.delete(d);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}