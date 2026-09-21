ALTER TABLE audit_log
    ADD COLUMN consumer_group VARCHAR(255),
    ADD COLUMN source_topic VARCHAR(255),
    ADD COLUMN source_partition INTEGER,
    ADD COLUMN source_offset BIGINT,
    ADD COLUMN attempt_count INTEGER;

ALTER TABLE audit_log
    ADD CONSTRAINT ck_audit_log_message_identity
        CHECK (
            -- Preserve existing audit records without Kafka message metadata.
            (
                consumer_group IS NULL
                AND source_topic IS NULL
                AND source_partition IS NULL
                AND source_offset IS NULL
                AND attempt_count IS NULL
            )
            OR
            -- Message audit records require a complete identity and attempt count.
            (
                consumer_group IS NOT NULL
                AND LENGTH(TRIM(consumer_group)) > 0
                AND source_topic IS NOT NULL
                AND LENGTH(TRIM(source_topic)) > 0
                AND source_partition IS NOT NULL
                AND source_partition >= 0
                AND source_offset IS NOT NULL
                AND source_offset >= 0
                AND attempt_count IS NOT NULL
                AND attempt_count >= 1
            )
        );

ALTER TABLE audit_log
    ADD CONSTRAINT uk_audit_log_message_event
        UNIQUE (
            consumer_group,
            source_topic,
            source_partition,
            source_offset,
            event_type
        );
