package com.example.realtime.audit.domain;

import com.example.realtime.transfer.domain.AccountTransfer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class AuditLogTest {

    private static final String TOPIC_ID = "Zn5tlfAjmGDui5eJn-Eb2g";

    @Test
    void createsMessageAuditWithoutTransferOrRequestId() {
        AuditLog audit = message("settlement", "transfer-command", 0, 0L, 1);

        assertThat(audit.getTransfer()).isNull();
        assertThat(audit.getRequestId()).isNull();
        assertThat(audit.getConsumerGroup()).isEqualTo("settlement");
        assertThat(audit.getSourceTopic()).isEqualTo("transfer-command");
        assertThat(audit.getSourceTopicId()).isEqualTo(TOPIC_ID);
        assertThat(audit.getSourcePartition()).isZero();
        assertThat(audit.getSourceOffset()).isZero();
        assertThat(audit.getAttemptCount()).isEqualTo(1);
        assertThat(audit.getEventType()).isEqualTo("TRANSFER_FAILED");
        assertThat(audit.getProcessingStatus()).isEqualTo("FAILED");
        assertThat(audit.getErrorCode()).isEqualTo("INVALID_MESSAGE");
        assertThat(audit.getErrorMessage()).isEqualTo("Invalid message");
        assertThat(audit.getId()).isNull();
        assertThat(audit.getCreatedAt()).isNull();
    }

    @Test
    void preservesOptionalBusinessReferences() {
        AccountTransfer transfer = mock(AccountTransfer.class);
        UUID requestId = UUID.randomUUID();
        AuditLog audit = AuditLog.recordMessage(transfer, requestId, "TRANSFER_FAILED", "FAILED",
                null, null, "settlement", "transfer-command", TOPIC_ID, 1, 42L, 3);

        assertThat(audit.getTransfer()).isSameAs(transfer);
        assertThat(audit.getRequestId()).isEqualTo(requestId);
        assertThat(audit.getSourcePartition()).isEqualTo(1);
        assertThat(audit.getSourceOffset()).isEqualTo(42L);
        assertThat(audit.getAttemptCount()).isEqualTo(3);
        assertThat(audit.getErrorCode()).isNull();
        assertThat(audit.getErrorMessage()).isNull();
    }

    @Test
    void preservesLegacyRecordWithoutMessageMetadata() {
        AuditLog audit = AuditLog.record(null, null, "LEGACY_EVENT", "FAILED", null, null);

        assertThat(audit.getEventType()).isEqualTo("LEGACY_EVENT");
        assertThat(audit.getConsumerGroup()).isNull();
        assertThat(audit.getSourceTopic()).isNull();
        assertThat(audit.getSourceTopicId()).isNull();
        assertThat(audit.getSourcePartition()).isNull();
        assertThat(audit.getSourceOffset()).isNull();
        assertThat(audit.getAttemptCount()).isNull();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t", "\n"})
    void rejectsMissingOrBlankMessageNames(String value) {
        assertThatThrownBy(() -> message(value, "topic", 0, 0L, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("consumerGroup must not be blank");
        assertThatThrownBy(() -> message("group", value, 0, 0L, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("sourceTopic must not be blank");
    }

    @Test
    void rejectsNamesLongerThan255Characters() {
        String tooLong = "x".repeat(256);
        assertThatThrownBy(() -> message(tooLong, "topic", 0, 0L, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("consumerGroup must not exceed 255 characters");
        assertThatThrownBy(() -> message("group", tooLong, 0, 0L, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("sourceTopic must not exceed 255 characters");
    }

    @Test
    void acceptsBoundaryValuesWithoutTrimmingIdentity() {
        String name = " " + "x".repeat(253) + " ";
        AuditLog audit = message(name, name, Integer.MAX_VALUE, Long.MAX_VALUE, Integer.MAX_VALUE);
        assertThat(audit.getConsumerGroup()).isEqualTo(name);
        assertThat(audit.getSourceTopic()).isEqualTo(name);
        assertThat(audit.getSourcePartition()).isEqualTo(Integer.MAX_VALUE);
        assertThat(audit.getSourceOffset()).isEqualTo(Long.MAX_VALUE);
        assertThat(audit.getAttemptCount()).isEqualTo(Integer.MAX_VALUE);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {-1, Integer.MIN_VALUE})
    void rejectsInvalidPartition(Integer partition) {
        assertThatThrownBy(() -> message("group", "topic", partition, 0L, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("sourcePartition must be non-null and non-negative");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {-1L, Long.MIN_VALUE})
    void rejectsInvalidOffset(Long offset) {
        assertThatThrownBy(() -> message("group", "topic", 0, offset, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("sourceOffset must be non-null and non-negative");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {0, -1})
    void rejectsInvalidAttemptCount(Integer count) {
        assertThatThrownBy(() -> message("group", "topic", 0, 0L, count))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("attemptCount must be non-null and positive");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void stillValidatesExistingRequiredFields(String value) {
        assertThatThrownBy(() -> AuditLog.recordMessage(null, null, value, "FAILED", null, null,
                "group", "topic", TOPIC_ID, 0, 0L, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("eventType must not be blank");
        assertThatThrownBy(() -> AuditLog.recordMessage(null, null, "TRANSFER_FAILED", value, null, null,
                "group", "topic", TOPIC_ID, 0, 0L, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("processingStatus must not be blank");
    }

    private AuditLog message(String group, String topic, Integer partition, Long offset, Integer count) {
        return AuditLog.recordMessage(null, null, "TRANSFER_FAILED", "FAILED",
                "INVALID_MESSAGE", "Invalid message", group, topic, TOPIC_ID, partition, offset, count);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"short", "Zn5tlfAjmGDui5eJn+Eb2g", "Zn5tlfAjmGDui5eJn-Eb2gX", "AAAAAAAAAAAAAAAAAAAAAA"})
    void rejectsAnythingButARealKafkaTopicId(String topicId) {
        // The zero ID is what V7 gives rows written before topic IDs were recorded.
        assertThatThrownBy(() -> AuditLog.recordMessage(null, null, "TRANSFER_FAILED", "FAILED", null, null,
                "group", "topic", topicId, 0, 0L, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("sourceTopicId must be a Kafka topic ID");
    }
}
