MERGE INTO app_config (config_key, config_value, description) KEY(config_key) VALUES
('WATCHER_ENABLED', 'false', 'Enable or disable file watcher service');
MERGE INTO app_config (config_key, config_value, description) KEY(config_key) VALUES
('MAX_RETRIES', '3', 'Maximum retry attempts for file processing');
MERGE INTO app_config (config_key, config_value, description) KEY(config_key) VALUES
('POLL_INTERVAL_SEC', '10', 'Polling interval when polling mode is enabled');
MERGE INTO app_config (config_key, config_value, description) KEY(config_key) VALUES
('DRY_RUN_ENABLED', 'false', 'If true, do not copy or rename files');
MERGE INTO app_config (config_key, config_value, description) KEY(config_key) VALUES
('PROCESSED_FILE_RETENTION_DAYS', '1', 'Retention period for .done files');
MERGE INTO app_config (config_key, config_value, description) KEY(config_key) VALUES
('DLQ_ENABLED', 'true', 'Enable Dead Letter Queue handling');
MERGE INTO app_config (config_key, config_value, description) KEY(config_key) VALUES
('DLQ_BASE_DIR', '/dlq', 'Base directory for DLQ files');

MERGE INTO participants (id, participant_code, participant_name, active) KEY(id) VALUES
('11111111-1111-1111-1111-111111111111', 'BANK1', 'Bank One', true);
MERGE INTO participants (id, participant_code, participant_name, active) KEY(id) VALUES
('22222222-2222-2222-2222-222222222222', 'BANK2', 'Bank Two', true);
MERGE INTO participants (id, participant_code, participant_name, active) KEY(id) VALUES
('33333333-3333-3333-3333-333333333333', 'BANK3', 'Bank Three', true);
MERGE INTO participants (id, participant_code, participant_name, active) KEY(id) VALUES
('44444444-4444-4444-4444-444444444444', 'BANK4', 'Bank Four', true);
MERGE INTO participants (id, participant_code, participant_name, active) KEY(id) VALUES
('55555555-5555-5555-5555-555555555555', 'BANK5', 'Bank Five', true);
MERGE INTO participants (id, participant_code, participant_name, active) KEY(id) VALUES
('66666666-6666-6666-6666-666666666666', 'BANK6', 'Bank Six', true);
MERGE INTO participants (id, participant_code, participant_name, active) KEY(id) VALUES
('77777777-7777-7777-7777-777777777777', 'BANK7', 'Bank Seven', true);
MERGE INTO participants (id, participant_code, participant_name, active) KEY(id) VALUES
('88888888-8888-8888-8888-888888888888', 'BANK8', 'Bank Eight', true);
MERGE INTO participants (id, participant_code, participant_name, active) KEY(id) VALUES
('99999999-9999-9999-9999-999999999999', 'BANK9', 'Bank Nine', true);
MERGE INTO participants (id, participant_code, participant_name, active) KEY(id) VALUES
('10101010-1010-1010-1010-101010101010', 'BANK10', 'Bank Ten', true);
MERGE INTO participants (id, participant_code, participant_name, active) KEY(id) VALUES
('10111011-1011-1011-1011-101110111011', 'BANK11', 'Bank Eleven - Inactive', false);

INSERT INTO participant_route_config (
    id, participant_id, config_name, route_group, priority, execution_type, execution_time,
    source_directory, source_file_pattern, destination_directory, dest_file_pattern, strip_version, active
) VALUES
-- BANK1 – Daily batch (highest priority)
(
    RANDOM_UUID(),
    '11111111-1111-1111-1111-111111111111',
    'BANK1_DAILY_BATCH',
    'DAILY',
    'P1_CRITICAL',
    'IMMEDIATE',
    NULL,
    'banks/reports/bank1',
    'file_1.txt',
    'landingzone/banks/reports/bank1',
    'BANK1_DAILY_file_1.txt',
    true,
    true
),
-- BANK1 – End of Day feed (lower priority)
(
    RANDOM_UUID(),
    '11111111-1111-1111-1111-111111111111',
    'BANK1_EOD',
    'EOD',
    'P2_HIGH',
    'SCHEDULED',
    TIME '23:00:00',
    'banks/reports/bank1',
    'file_2.txt',
    'landingzone/banks/reports/bank1',
    '',
    false,
    true
),
-- BANK1 – Intraday feed (lower priority)
(
    RANDOM_UUID(),
    '11111111-1111-1111-1111-111111111111',
    'BANK1_INTRADAY',
    'INTRADAY',
    'P3_STANDARD',
    'SCHEDULED',
    TIME '15:00:00',
    'banks/reports/bank1',
    'file_3.txt',
    'landingzone/banks/reports/bank1',
    '',
    false,
    true
),
(
    RANDOM_UUID(),
    '11111111-1111-1111-1111-111111111111',
    'BANK1_EOD_BATCH',
    'DAILY',
    'P5_BATCH',
    'IMMEDIATE',
    NULL,
    'banks/reports/bank1',
    'file_4.txt',
    'landingzone/banks/reports/bank1',
    'BANK1_DAILY_BATCH_file_4.txt',
    true,
    true
),
-- BANK1 – Reconciliation files
(
    RANDOM_UUID(),
    '11111111-1111-1111-1111-111111111111',
    'BANK1_RECON',
    'RECON',
     'P6_BACKGROUND',
     'SCHEDULED',
     TIME '22:00:00',
    'banks/reports/bank1',
    'file_5.txt',
    'landingzone/banks/reports/bank1',
    '',
    false,
    true
),
-- BANK2 – Daily batch (highest priority)
(
    RANDOM_UUID(),
    '22222222-2222-2222-2222-222222222222',
    'BANK1_DAILY_BATCH',
    'DAILY',
    'P1_CRITICAL',
    'IMMEDIATE',
    NULL,
    'banks/reports/bank2',
    'file_1_2.9.txt',
    'landingzone/banks/reports/bank2',
    'BANK2_DAILY_file_1.txt',
    true,
    true
),
-- BANK2 – End of Day feed (lower priority)
(
    RANDOM_UUID(),
    '22222222-2222-2222-2222-222222222222',
    'BANK2_EOD',
    'EOD',
    'P2_HIGH',
    'SCHEDULED',
    TIME '23:00:00',
    'banks/reports/bank2',
    'file_2.txt',
    'landingzone/banks/reports/bank2',
    '',
    false,
    true
),
-- BANK2 – Intraday feed (lower priority)
(
    RANDOM_UUID(),
    '22222222-2222-2222-2222-222222222222',
    'BANK2_INTRADAY',
    'INTRADAY',
    'P3_STANDARD',
    'SCHEDULED',
    TIME '15:00:00',
    'banks/reports/bank2',
    'file_3.txt',
    'landingzone/banks/reports/bank2',
    '',
    false,
    true
),
(
    RANDOM_UUID(),
    '22222222-2222-2222-2222-222222222222',
    'BANK2_EOD_BATCH',
    'DAILY',
    'P5_BATCH',
    'IMMEDIATE',
    NULL,
    'banks/reports/bank2',
    'file_4.2.8.txt',
    'landingzone/banks/reports/bank2',
    'BANK2_DAILY_BATCH_file_4.txt',
    true,
    true
),
-- BANK2 – Reconciliation files
(
    RANDOM_UUID(),
    '22222222-2222-2222-2222-222222222222',
    'BANK2_RECON',
    'RECON',
     'P6_BACKGROUND',
     'SCHEDULED',
     TIME '22:00:00',
    'banks/reports/bank2',
    'file_6.txt',
    'landingzone/banks/reports/bank2',
    '',
    false,
    true
);

/*CREATE TABLE file_transfer_audit (
    id UUID PRIMARY KEY,
    bank_code VARCHAR(20),
    file_name VARCHAR(255),
    action VARCHAR(20),
    timestamp TIMESTAMP
);*/