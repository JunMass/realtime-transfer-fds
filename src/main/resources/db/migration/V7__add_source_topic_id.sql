-- A deleted and recreated Kafka topic reuses its name, partitions and offsets, but gets a new topic ID.
-- Until V7 the message identity was group/topic/partition/offset, so offset 0 of a recreated topic
-- matched the old offset 0 and a new transfer was skipped as already processed.
-- V7 adds the topic ID (Kafka's base64 form, as kafka-topics --describe prints it) to that identity.
--
-- Rows written before V7 never recorded a topic ID. They get Kafka's reserved zero ID
-- (AAAAAAAAAAAAAAAAAAAAAA), which a broker never assigns, so no live message can match them.
-- They stay as history.
--
-- Deploy only after the old consumers are stopped with no lag, as with V3. A message that was read
-- but not acknowledged before V7 is otherwise processed again under its real topic ID.

ALTER TABLE transfer_message_state ADD COLUMN source_topic_id VARCHAR(22);

UPDATE transfer_message_state SET source_topic_id = 'AAAAAAAAAAAAAAAAAAAAAA';

ALTER TABLE transfer_message_state ALTER COLUMN source_topic_id SET NOT NULL;

ALTER TABLE transfer_message_state
    ADD CONSTRAINT ck_transfer_message_state_topic_id
        CHECK (source_topic_id ~ '^[A-Za-z0-9_-]{22}$');

ALTER TABLE transfer_message_state DROP CONSTRAINT transfer_message_state_pkey;

ALTER TABLE transfer_message_state
    ADD CONSTRAINT transfer_message_state_pkey
        PRIMARY KEY (consumer_group, source_topic, source_topic_id, source_partition, source_offset);

ALTER TABLE audit_log ADD COLUMN source_topic_id VARCHAR(22);

-- Only message audits have an identity; other audit rows keep every identity column NULL.
UPDATE audit_log SET source_topic_id = 'AAAAAAAAAAAAAAAAAAAAAA' WHERE consumer_group IS NOT NULL;

ALTER TABLE audit_log DROP CONSTRAINT ck_audit_log_message_identity;

ALTER TABLE audit_log
    ADD CONSTRAINT ck_audit_log_message_identity
        CHECK (
            (
                consumer_group IS NULL
                AND source_topic IS NULL
                AND source_topic_id IS NULL
                AND source_partition IS NULL
                AND source_offset IS NULL
                AND attempt_count IS NULL
            )
            OR
            (
                consumer_group IS NOT NULL
                AND LENGTH(TRIM(consumer_group)) > 0
                AND source_topic IS NOT NULL
                AND LENGTH(TRIM(source_topic)) > 0
                AND source_topic_id IS NOT NULL
                AND source_topic_id ~ '^[A-Za-z0-9_-]{22}$'
                AND source_partition IS NOT NULL
                AND source_partition >= 0
                AND source_offset IS NOT NULL
                AND source_offset >= 0
                AND attempt_count IS NOT NULL
                AND attempt_count >= 1
            )
        );

ALTER TABLE audit_log DROP CONSTRAINT uk_audit_log_message_event;

ALTER TABLE audit_log
    ADD CONSTRAINT uk_audit_log_message_event
        UNIQUE (
            consumer_group,
            source_topic,
            source_topic_id,
            source_partition,
            source_offset,
            event_type
        );
