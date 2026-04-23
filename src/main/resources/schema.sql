select 'hello' from dual;

DROP TABLE IF EXISTS file_transfer_audit;
DROP TABLE IF EXISTS participant_route_config;
DROP TABLE IF EXISTS participants;
DROP TABLE IF EXISTS app_config;

CREATE TABLE IF NOT EXISTS app_config (
  config_key VARCHAR(255) PRIMARY KEY,
  config_value VARCHAR(255),
  description VARCHAR(255)

);

CREATE TABLE IF NOT EXISTS participant_route_config (
  id VARCHAR(36) PRIMARY KEY,
  participant_id VARCHAR(36) NOT NULL,
  config_name VARCHAR(255) NOT NULL,
  route_group VARCHAR(50),
  priority VARCHAR(50),
  execution_type VARCHAR(50),
  execution_time TIME,
  source_directory VARCHAR(255),
  source_file_pattern VARCHAR(255),
  destination_directory VARCHAR(255),
  dest_file_pattern VARCHAR(255),
  strip_version BOOLEAN,
  active BOOLEAN
);

CREATE TABLE IF NOT EXISTS participants (
  id VARCHAR(36) PRIMARY KEY,
  participant_code VARCHAR(50) NOT NULL,
  participant_name VARCHAR(255),
  active BOOLEAN
);

/*CREATE TABLE file_transfer_audit (
    id UUID PRIMARY KEY,
    bank_code VARCHAR(20),
    file_name VARCHAR(255),
    action VARCHAR(20),
    timestamp TIMESTAMP
);*/

DROP TABLE IF EXISTS file_transfer_audit;

CREATE TABLE file_transfer_audit (
    id UUID PRIMARY KEY,
    participant_id UUID,
    file_name VARCHAR(255),
    file_path VARCHAR(500),
    checksum VARCHAR(255),
    attempt INT NOT NULL DEFAULT 0,
    dry_run BOOLEAN,
    created_at TIMESTAMP,
    processed_at TIMESTAMP,
    error_message TEXT,
    destination_path VARCHAR(500),
    status VARCHAR(50),
    CONSTRAINT uq_checksum UNIQUE (checksum)
);
CREATE INDEX idx_audit_checksum ON file_transfer_audit(checksum);
CREATE INDEX idx_audit_participant ON file_transfer_audit(participant_id);

--ALTER TABLE file_transfer_audit ADD COLUMN IF NOT EXISTS attempt INT NOT NULL DEFAULT 0;
--ALTER TABLE file_transfer_audit
--ADD COLUMN IF NOT EXISTS destination_path VARCHAR(500);