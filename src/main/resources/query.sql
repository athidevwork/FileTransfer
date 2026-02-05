-- Active participants
SELECT * FROM participants_config WHERE active = true;

-- Failed or DLQ files
SELECT * FROM file_transfer_audit
WHERE status IN ('FAILED', 'DLQ');

-- Files per participant
SELECT participant_id, COUNT(*)
FROM file_transfer_audit
GROUP BY participant_id;
