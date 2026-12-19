package com.example.realtime.transfer.messaging.recovery;

import com.example.realtime.audit.domain.AuditLog;
import com.example.realtime.audit.service.AuditLogService;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.consumer.TransferMessageIdentity;
import com.example.realtime.transfer.messaging.consumer.TransferMessageTransactions;
import com.example.realtime.transfer.messaging.exception.DltPublishException;
import com.example.realtime.transfer.messaging.producer.TransferDltErrorCode;
import com.example.realtime.transfer.messaging.producer.TransferDltPublisher;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.example.realtime.transfer.messaging.recovery.TransferFailureRecoveryService.DLT_PUBLISHED;
import static com.example.realtime.transfer.messaging.recovery.TransferFailureRecoveryService.FINAL_FAILURE;
import static com.example.realtime.transfer.messaging.recovery.TransferFailureRecoveryService.RecoveryResult.ALREADY_RECORDED;
import static com.example.realtime.transfer.messaging.recovery.TransferFailureRecoveryService.RecoveryResult.PUBLISHED_AND_RECORDED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferFailureRecoveryServiceTest {

    private static final UUID REQUEST_ID = UUID.fromString("98f9bbe1-e7fa-4fb3-bfab-a02cfc431682");
    private static final String GROUP = "settlement";
    private static final String TOPIC = "transfer-command";
    private static final String TOPIC_ID = "Zn5tlfAjmGDui5eJn-Eb2g";
    private static final String RECREATED_TOPIC_ID = "jZaovnNFmWr-jsXfRYg8Ig";
    private static final TransferMessageIdentity ID = new TransferMessageIdentity(GROUP, TOPIC, TOPIC_ID, 1, 42L);
    private static final TransferDltErrorCode CODE = TransferDltErrorCode.INSUFFICIENT_BALANCE;

    @Mock private AuditLogService audit;
    @Mock private TransferDltPublisher publisher;
    @Mock private TransferMessageTransactions transactions;
    private TransferFailureRecoveryService service;
    private ConsumerRecord<String, TransferCommand> original;

    @BeforeEach
    void setUp() {
        service = new TransferFailureRecoveryService(audit, publisher, transactions);
        org.mockito.Mockito.lenient().when(transactions.recordFailure(any())).thenAnswer(invocation -> {
            AuditLog proposed = invocation.getArgument(0);
            return Optional.ofNullable(audit.saveMessage(proposed));
        });
        original = new ConsumerRecord<>(TOPIC, 1, 42L, "1",
                new TransferCommand(REQUEST_ID, 1L, 2L, new BigDecimal("100.00")));
    }

    @AfterEach
    void clearInterruption() {
        Thread.interrupted();
    }

    @Test
    void storesFinalFailureBeforePublishingAndConfirmationAfterwards() {
        persistSuccessfully();

        assertThat(recover()).isEqualTo(PUBLISHED_AND_RECORDED);

        var order = inOrder(audit, publisher);
        order.verify(audit).findMessage(GROUP, TOPIC, TOPIC_ID, 1, 42L, FINAL_FAILURE);
        order.verify(audit).findMessage(GROUP, TOPIC, TOPIC_ID, 1, 42L, DLT_PUBLISHED);
        var failure = ArgumentCaptor.forClass(AuditLog.class);
        order.verify(audit).saveMessage(failure.capture());
        order.verify(publisher).publishCommand(original, GROUP, CODE);
        var confirmation = ArgumentCaptor.forClass(AuditLog.class);
        order.verify(audit).saveMessage(confirmation.capture());
        order.verifyNoMoreInteractions();
        assertThat(failure.getValue().getEventType()).isEqualTo(FINAL_FAILURE);
        assertThat(failure.getValue().getProcessingStatus()).isEqualTo("FAILED");
        assertThat(failure.getValue().getErrorCode()).isEqualTo(CODE.name());
        assertThat(failure.getValue().getErrorMessage()).isEqualTo("Insufficient account balance");
        assertThat(failure.getValue().getRequestId()).isEqualTo(REQUEST_ID);
        assertThat(failure.getValue().getTransfer()).isNull();
        assertThat(failure.getValue().getAttemptCount()).isEqualTo(3);
        assertThat(confirmation.getValue().getEventType()).isEqualTo(DLT_PUBLISHED);
        assertThat(confirmation.getValue().getProcessingStatus()).isEqualTo("SENT");
        assertThat(confirmation.getValue().getErrorCode()).isEqualTo(CODE.name());
        assertThat(confirmation.getValue().getErrorMessage()).isNull();
        assertThat(confirmation.getValue().getAttemptCount()).isEqualTo(3);
    }

    @Test
    void resumesPersistedDecisionWithoutReclassifyingOrResettingAttempts() {
        stored(FINAL_FAILURE, failure());
        persistSuccessfully();
        assertThat(service.recoverCommand(original, ID, TransferDltErrorCode.RETRIES_EXHAUSTED, 1))
                .isEqualTo(PUBLISHED_AND_RECORDED);
        verify(publisher).publishCommand(original, GROUP, CODE);
        verify(audit, never()).saveMessage(argThat(row -> FINAL_FAILURE.equals(row.getEventType())));
        verify(audit).saveMessage(argThat(row -> DLT_PUBLISHED.equals(row.getEventType())
                && row.getAttemptCount() == 3 && CODE.name().equals(row.getErrorCode())));
    }

    @Test
    void bothMarkersSkipPublishingAndSaving() {
        stored(FINAL_FAILURE, failure());
        stored(DLT_PUBLISHED, confirmation());
        assertThat(recover()).isEqualTo(ALREADY_RECORDED);
        verifyNoInteractions(publisher);
        verify(audit, never()).saveMessage(any());
    }

    @Test
    void orphanConfirmationIsNotSuccessfulRecovery() {
        when(audit.findMessage(GROUP, TOPIC, TOPIC_ID, 1, 42L, FINAL_FAILURE)).thenReturn(Optional.empty());
        stored(DLT_PUBLISHED, confirmation());
        assertThatThrownBy(this::recover).isInstanceOf(IllegalStateException.class)
                .hasMessage("DLT confirmation exists without a final failure record");
        verifyNoInteractions(publisher);
        verify(audit, never()).saveMessage(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {FINAL_FAILURE, DLT_PUBLISHED})
    void readFailureIsNotTreatedAsAnAbsentRecord(String event) {
        var failure = new IllegalStateException("database unavailable");
        if (DLT_PUBLISHED.equals(event)) {
            when(audit.findMessage(GROUP, TOPIC, TOPIC_ID, 1, 42L, FINAL_FAILURE)).thenReturn(Optional.empty());
        }
        when(audit.findMessage(GROUP, TOPIC, TOPIC_ID, 1, 42L, event)).thenThrow(failure);
        assertThatThrownBy(this::recover).isSameAs(failure);
        verifyNoInteractions(publisher);
        verify(audit, never()).saveMessage(any());
    }

    @Test
    void failureToSaveFinalDecisionPreventsPublishing() {
        var failure = new IllegalStateException("save failed");
        when(audit.saveMessage(any())).thenThrow(failure);
        assertThatThrownBy(this::recover).isSameAs(failure);
        verifyNoInteractions(publisher);
        verify(audit, times(1)).saveMessage(any());
    }

    @Test
    void publishingFailurePreventsConfirmation() {
        persistSuccessfully();
        var failure = new DltPublishException(new IllegalStateException("broker failed"));
        when(publisher.publishCommand(original, GROUP, CODE)).thenThrow(failure);
        assertThatThrownBy(this::recover).isSameAs(failure);
        verify(audit, never()).saveMessage(argThat(row -> DLT_PUBLISHED.equals(row.getEventType())));
    }

    @Test
    void confirmationSaveFailureIsPropagatedDespiteSuccessfulPublication() {
        stored(FINAL_FAILURE, failure());
        var failure = new IllegalStateException("confirmation save failed");
        when(audit.saveMessage(any())).thenThrow(failure);
        assertThatThrownBy(this::recover).isSameAs(failure);
        var order = inOrder(publisher, audit);
        order.verify(publisher).publishCommand(original, GROUP, CODE);
        order.verify(audit).saveMessage(argThat(row -> DLT_PUBLISHED.equals(row.getEventType())));
    }

    @Test
    void replaysAfterConfirmationFailureMayRepublishButCompletedRecoveryDoesNot() {
        Map<String, AuditLog> persisted = new HashMap<>();
        org.mockito.Mockito.doAnswer(call -> {
            if (persisted.containsKey(FINAL_FAILURE)) return Optional.of(persisted.get(FINAL_FAILURE));
            return Optional.of(audit.saveMessage(call.getArgument(0)));
        }).when(transactions).recordFailure(any());
        when(audit.findMessage(eq(GROUP), eq(TOPIC), eq(TOPIC_ID), eq(1), eq(42L), anyString()))
                .thenAnswer(call -> Optional.ofNullable(persisted.get(call.getArgument(5))));
        var interruptedSave = new IllegalStateException("confirmation not persisted");
        boolean[] failConfirmationOnce = {true};
        when(audit.saveMessage(any())).thenAnswer(call -> {
            AuditLog row = call.getArgument(0);
            if (DLT_PUBLISHED.equals(row.getEventType()) && failConfirmationOnce[0]) {
                failConfirmationOnce[0] = false;
                throw interruptedSave;
            }
            persisted.put(row.getEventType(), row);
            return row;
        });

        assertThatThrownBy(this::recover).isSameAs(interruptedSave);
        assertThat(persisted).containsOnlyKeys(FINAL_FAILURE);
        assertThat(service.recoverCommand(original, ID, TransferDltErrorCode.RETRIES_EXHAUSTED, 1))
                .isEqualTo(PUBLISHED_AND_RECORDED);
        assertThat(recover()).isEqualTo(ALREADY_RECORDED);
        verify(publisher, times(2)).publishCommand(original, GROUP, CODE);
        verify(audit, times(1)).saveMessage(argThat(row -> FINAL_FAILURE.equals(row.getEventType())));
        assertThat(persisted.get(DLT_PUBLISHED).getAttemptCount()).isEqualTo(3);
    }

    @ParameterizedTest
    @ValueSource(strings = {"request", "code", "attempts", "status", "group", "topicId", "offset", "event", "summary"})
    void rejectsInconsistentConfirmation(String invalidField) {
        stored(FINAL_FAILURE, failure());
        stored(DLT_PUBLISHED, AuditLog.recordMessage(null,
                invalidField.equals("request") ? UUID.randomUUID() : REQUEST_ID,
                invalidField.equals("event") ? "OTHER_EVENT" : DLT_PUBLISHED,
                invalidField.equals("status") ? "FAILED" : "SENT",
                invalidField.equals("code") ? "UNKNOWN" : CODE.name(),
                invalidField.equals("summary") ? "untrusted-value" : null,
                invalidField.equals("group") ? "other" : GROUP, TOPIC,
                invalidField.equals("topicId") ? RECREATED_TOPIC_ID : TOPIC_ID, 1,
                invalidField.equals("offset") ? 43L : 42L,
                invalidField.equals("attempts") ? 1 : 3));
        assertThatThrownBy(this::recover).isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("untrusted-value");
        verifyNoInteractions(publisher);
        verify(audit, never()).saveMessage(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"request", "code", "status", "group", "topicId", "offset", "event"})
    void rejectsInvalidStoredFailureBeforePublishing(String invalidField) {
        stored(FINAL_FAILURE, AuditLog.recordMessage(null,
                invalidField.equals("request") ? UUID.randomUUID() : REQUEST_ID,
                invalidField.equals("event") ? "OTHER_EVENT" : FINAL_FAILURE,
                invalidField.equals("status") ? "SENT" : "FAILED",
                invalidField.equals("code") ? "untrusted-value" : CODE.name(), "Stored summary",
                invalidField.equals("group") ? "other" : GROUP, TOPIC,
                invalidField.equals("topicId") ? RECREATED_TOPIC_ID : TOPIC_ID, 1,
                invalidField.equals("offset") ? 43L : 42L, 3));
        assertThatThrownBy(this::recover).isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("untrusted-value");
        verifyNoInteractions(publisher);
        verify(audit, never()).saveMessage(any());
    }

    @Test
    void rawRecoveryPreservesBytesAndDoesNotStoreRawContentInAuditSummary() {
        persistSuccessfully();
        byte[] raw = "malformed-message-with-secret".getBytes(StandardCharsets.UTF_8);
        ConsumerRecord<byte[], byte[]> record = new ConsumerRecord<>(TOPIC, 1, 42L, null, raw);
        assertThat(service.recoverRaw(record, ID, TransferDltErrorCode.INVALID_MESSAGE, null, 1))
                .isEqualTo(PUBLISHED_AND_RECORDED);
        verify(publisher).publishRaw(record, GROUP, TransferDltErrorCode.INVALID_MESSAGE, null);
        var rows = ArgumentCaptor.forClass(AuditLog.class);
        verify(audit, times(2)).saveMessage(rows.capture());
        assertThat(rows.getAllValues().getFirst().getRequestId()).isNull();
        assertThat(rows.getAllValues().getFirst().getErrorMessage())
                .isEqualTo("Message could not be deserialized").doesNotContain("secret");
        assertThat(rows.getAllValues().getLast().getErrorMessage()).isNull();
    }

    @Test
    void rawReplayKeepsPreviouslyKnownRequestId() {
        stored(FINAL_FAILURE, failure());
        persistSuccessfully();
        ConsumerRecord<byte[], byte[]> record = new ConsumerRecord<>(TOPIC, 1, 42L, null, new byte[]{1});
        service.recoverRaw(record, ID, TransferDltErrorCode.INVALID_MESSAGE, null, 1);
        verify(publisher).publishRaw(record, GROUP, CODE, REQUEST_ID);
        verify(audit).saveMessage(argThat(row -> REQUEST_ID.equals(row.getRequestId())
                && row.getAttemptCount() == 3));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void invalidAttemptCountDoesNotAccessDependencies(int attempts) {
        assertThatThrownBy(() -> service.recoverCommand(original, ID, CODE, attempts))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(audit, publisher);
    }

    @ParameterizedTest
    @ValueSource(strings = {"topic", "partition", "offset"})
    void identityForAnotherRecordIsRejectedBeforeAnyLookup(String field) {
        var other = new TransferMessageIdentity(GROUP, field.equals("topic") ? "other-topic" : TOPIC, TOPIC_ID,
                field.equals("partition") ? 2 : 1, field.equals("offset") ? 43L : 42L);
        assertThatThrownBy(() -> service.recoverCommand(original, other, CODE, 3))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(audit, publisher, transactions);
    }

    @Test
    void auditsCarryTheTopicIdOfTheMessage() {
        persistSuccessfully();
        recover();
        var rows = ArgumentCaptor.forClass(AuditLog.class);
        verify(audit, times(2)).saveMessage(rows.capture());
        assertThat(rows.getAllValues()).extracting(AuditLog::getSourceTopicId).containsOnly(TOPIC_ID);
    }

    @Test
    void preexistingInterruptionStopsBeforeReading() {
        Thread.currentThread().interrupt();
        assertThatThrownBy(this::recover).isInstanceOf(IllegalStateException.class)
                .hasCauseInstanceOf(InterruptedException.class);
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
        verifyNoInteractions(audit, publisher);
    }

    @Test
    void interruptionAfterFailureSavePreventsPublishing() {
        when(audit.saveMessage(any())).thenAnswer(call -> {
            Thread.currentThread().interrupt();
            return call.getArgument(0);
        });
        assertThatThrownBy(this::recover).isInstanceOf(IllegalStateException.class)
                .hasCauseInstanceOf(InterruptedException.class);
        verifyNoInteractions(publisher);
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
    }

    @Test
    void declaresThatRecoveryMustNotRunInsideAnExistingTransaction() {
        assertThat(TransferFailureRecoveryService.class.getAnnotation(Transactional.class).propagation())
                .isEqualTo(Propagation.NEVER);
    }

    private TransferFailureRecoveryService.RecoveryResult recover() {
        return service.recoverCommand(original, ID, CODE, 3);
    }

    @Test
    void concurrentSuccessPreventsFailureAuditAndDlt() {
        org.mockito.Mockito.doReturn(Optional.empty()).when(transactions).recordFailure(any());
        assertThat(recover()).isEqualTo(TransferFailureRecoveryService.RecoveryResult.ALREADY_COMPLETED);
        verify(audit, never()).saveMessage(any());
        verifyNoInteractions(publisher);
    }

    @Test
    void busyMessagePreventsFailureAuditAndDlt() {
        org.mockito.Mockito.doThrow(new com.example.realtime.transfer.messaging.consumer.TransferMessageBusyException(null))
                .when(transactions).recordFailure(any());
        assertThatThrownBy(this::recover).isInstanceOf(
                com.example.realtime.transfer.messaging.consumer.TransferMessageBusyException.class);
        verify(audit, never()).saveMessage(any());
        verifyNoInteractions(publisher);
    }

    private AuditLog failure() {
        return AuditLog.recordMessage(null, REQUEST_ID, FINAL_FAILURE, "FAILED", CODE.name(),
                "Previously persisted summary", GROUP, TOPIC, TOPIC_ID, 1, 42L, 3);
    }

    private AuditLog confirmation() {
        return AuditLog.recordMessage(null, REQUEST_ID, DLT_PUBLISHED, "SENT", CODE.name(),
                null, GROUP, TOPIC, TOPIC_ID, 1, 42L, 3);
    }

    private void stored(String event, AuditLog record) {
        when(audit.findMessage(GROUP, TOPIC, TOPIC_ID, 1, 42L, event)).thenReturn(Optional.of(record));
        if (FINAL_FAILURE.equals(event)) {
            org.mockito.Mockito.lenient().doReturn(Optional.of(record)).when(transactions)
                    .recordFailure(org.mockito.ArgumentMatchers.same(record));
        }
    }

    private void persistSuccessfully() {
        when(audit.saveMessage(any())).thenAnswer(call -> call.getArgument(0));
    }
}
