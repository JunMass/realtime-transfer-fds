CREATE TABLE transfer_message_state (
    consumer_group VARCHAR(255) NOT NULL CHECK (btrim(consumer_group) <> ''),
    source_topic VARCHAR(255) NOT NULL CHECK (btrim(source_topic) <> ''),
    source_partition INTEGER NOT NULL CHECK (source_partition >= 0),
    source_offset BIGINT NOT NULL CHECK (source_offset >= 0),
    state VARCHAR(16) NOT NULL CHECK (state IN ('OPEN', 'COMPLETED', 'FAILED')),
    PRIMARY KEY (consumer_group, source_topic, source_partition, source_offset)
);

-- Deploy only after stopping all pre-V3 consumers, including in-flight transactions.
INSERT INTO transfer_message_state
    (consumer_group, source_topic, source_partition, source_offset, state)
SELECT consumer_group, source_topic, source_partition, source_offset, 'FAILED'
FROM audit_log
WHERE event_type = 'FINAL_FAILURE' AND consumer_group IS NOT NULL;
