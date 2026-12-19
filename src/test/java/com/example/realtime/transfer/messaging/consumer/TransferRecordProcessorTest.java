package com.example.realtime.transfer.messaging.consumer;

import com.example.realtime.account.exception.AccountNotFoundException;
import com.example.realtime.audit.domain.AuditLog;
import com.example.realtime.audit.service.AuditLogService;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.producer.TransferDltErrorCode;
import com.example.realtime.transfer.messaging.recovery.TransferFailureRecoveryService;
import com.example.realtime.transfer.service.CompletedTransferLookup;
import tools.jackson.databind.json.JsonMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionSystemException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TransferRecordProcessorTest {
    private final TransferCommandHandler handler = mock(TransferCommandHandler.class);
    private final TransferMessageTransactions transactions = mock(TransferMessageTransactions.class);
    private final CompletedTransferLookup lookup = mock(CompletedTransferLookup.class);
    private final AuditLogService audits = mock(AuditLogService.class);
    private final TransferFailureRecoveryService recovery = mock(TransferFailureRecoveryService.class);
    private final TransferRecordProcessor.Pause pause = mock(TransferRecordProcessor.Pause.class);
    private final AtomicLong clock = new AtomicLong();
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final TransferCommand command = new TransferCommand(UUID.randomUUID(), 1L, 2L, new BigDecimal("10.00"));
    private final io.micrometer.core.instrument.simple.SimpleMeterRegistry registry = new io.micrometer.core.instrument.simple.SimpleMeterRegistry();
    private static final String TOPIC_ID = TransferMessageStateStoreTest.TOPIC_ID;
    private static final String RECREATED_TOPIC_ID = "jZaovnNFmWr-jsXfRYg8Ig";
    private static final TransferMessageIdentity ID =
            new TransferMessageIdentity("settlement", "transfer-command", TOPIC_ID, 0, 7);
    // The broker's answers, one per lookup; the last one repeats.
    private final java.util.Deque<String> brokerTopicIds = new java.util.ArrayDeque<>(java.util.List.of(TOPIC_ID));
    private final AtomicLong brokerLookups = new AtomicLong();
    private final KafkaTopicIds topicIds = new KafkaTopicIds(topic -> {
        brokerLookups.incrementAndGet();
        return org.apache.kafka.common.Uuid.fromString(
                brokerTopicIds.size() > 1 ? brokerTopicIds.poll() : brokerTopicIds.peek());
    });
    private final TransferRecordProcessor processor = new TransferRecordProcessor(handler, lookup, audits,
            recovery, mapper, "settlement", transactions, topicIds, clock::get, pause,
            new com.example.realtime.operations.ProcessingMetrics(registry));

    private long count(String outcome) {
        var timer = registry.find("fds.transfer.consume").tag("outcome", outcome).timer();
        return timer == null ? 0 : timer.count();
    }

    @Test void metricsCountReplaysAsInvocationsNotNewTransfers() throws Exception {
        doReturn(TransferMessageStateStore.State.COMPLETED).when(transactions).settle(any(), any(), same(handler));
        processor.process(record());
        processor.process(record());
        assertThat(count("COMPLETED_STATE")).isEqualTo(2);
        verifyNoInteractions(handler);
    }

    @Test void metricsSeparateRecoveryReturnAndRecoveryFailureFromCompletedState() throws Exception {
        doThrow(new AccountNotFoundException()).when(handler).handle(any());
        processor.process(record());
        assertThat(count("RECOVERY_RETURNED")).isEqualTo(1);
        assertThat(count("COMPLETED_STATE")).isZero();
        doThrow(new IllegalStateException("dlt unavailable")).when(recovery).recoverCommand(any(), any(), any(), anyInt());
        assertThatThrownBy(() -> processor.process(record())).isInstanceOf(IllegalStateException.class);
        assertThat(count("ERROR")).isEqualTo(1);
        assertThat(count("RECOVERY_RETURNED")).isEqualTo(1);
    }

    @Test void metricsCountRetryDecisionsButOnlyOneFinalProcessingTimer() throws Exception {
        doThrow(transientFailure("40001")).doNothing().when(handler).handle(any());
        processor.process(record());
        assertThat(count("COMPLETED_STATE")).isEqualTo(1);
        assertThat(count("ERROR")).isZero();
        assertThat(registry.get("fds.transfer.retry").counter().count()).isEqualTo(1);
    }

    @org.junit.jupiter.api.BeforeEach void delegateSettlement() {
        when(transactions.prepare(any())).thenReturn(true);
        when(transactions.settle(any(), any(), same(handler))).thenAnswer(invocation -> {
            handler.handle(invocation.getArgument(1));
            return TransferMessageStateStore.State.COMPLETED;
        });
    }

    @Test void busyMessageStopsWithoutRetryOrFailureDecision() throws Exception {
        doThrow(new TransferMessageBusyException(new SQLException("locked", "55P03")))
                .when(transactions).settle(any(), any(), same(handler));
        assertThatThrownBy(() -> processor.process(record())).isInstanceOf(TransferMessageBusyException.class);
        verifyNoInteractions(handler, recovery, pause, lookup);
    }

    @Test void committedMessageSkipsSettlement() throws Exception {
        doReturn(TransferMessageStateStore.State.COMPLETED).when(transactions).settle(any(), any(), same(handler));
        processor.process(record());
        verifyNoInteractions(handler, recovery);
    }

    @Test void concurrentlyFailedMessageRequiresDurableAudit() throws Exception {
        doReturn(TransferMessageStateStore.State.FAILED).when(transactions).settle(any(), any(), same(handler));
        assertThatThrownBy(() -> processor.process(record())).isInstanceOf(IllegalStateException.class)
                .hasMessage("Failed message has no failure audit");
        verifyNoInteractions(handler, recovery);
    }

    @AfterEach void clearInterrupt() { Thread.interrupted(); }

    @Test void newMessageAsksTheBrokerOnceAndUsesItsTopicId() throws Exception {
        processor.process(record());
        processor.process(new ConsumerRecord<>("transfer-command", 0, 8, new byte[]{49}, mapper.writeValueAsBytes(command)));
        verify(transactions).prepare(ID);
        verify(transactions).settle(eq(ID), eq(command), same(handler));
        verify(transactions).prepare(new TransferMessageIdentity("settlement", "transfer-command", TOPIC_ID, 0, 8));
        assertThat(brokerLookups).hasValue(1);
    }

    @Test void redeliveryChecksTheTopicIdAgainAndKeepsTheExistingRow() throws Exception {
        when(transactions.prepare(ID)).thenReturn(false);
        doReturn(TransferMessageStateStore.State.COMPLETED).when(transactions).settle(any(), any(), same(handler));
        brokerTopicIds.clear();
        brokerTopicIds.addAll(java.util.List.of(TOPIC_ID, TOPIC_ID));
        processor.process(record());
        verify(transactions, times(1)).prepare(any());
        verify(transactions).settle(eq(ID), eq(command), same(handler));
        assertThat(brokerLookups).hasValue(2);
        verifyNoInteractions(handler, recovery);
    }

    @Test void recreatedTopicGetsANewIdentityInsteadOfTheOldCompletedRow() throws Exception {
        // The cached ID is the old topic's; offset 7 already has a COMPLETED row under it.
        brokerTopicIds.clear();
        brokerTopicIds.addAll(java.util.List.of(TOPIC_ID, RECREATED_TOPIC_ID));
        var recreated = new TransferMessageIdentity("settlement", "transfer-command", RECREATED_TOPIC_ID, 0, 7);
        when(transactions.prepare(ID)).thenReturn(false);
        when(transactions.prepare(recreated)).thenReturn(true);

        processor.process(record());

        var order = inOrder(transactions, audits, handler);
        order.verify(transactions).prepare(ID);
        order.verify(transactions).prepare(recreated);
        order.verify(audits).findMessage("settlement", "transfer-command", RECREATED_TOPIC_ID, 0, 7L, "FINAL_FAILURE");
        order.verify(transactions).settle(eq(recreated), eq(command), same(handler));
        order.verify(handler).handle(command);
        verify(transactions, never()).settle(eq(ID), any(), any());
        assertThat(brokerLookups).hasValue(2);
    }

    @Test void recreatedTopicFailureIsRecordedUnderTheNewTopicId() throws Exception {
        brokerTopicIds.clear();
        brokerTopicIds.addAll(java.util.List.of(TOPIC_ID, RECREATED_TOPIC_ID));
        var recreated = new TransferMessageIdentity("settlement", "transfer-command", RECREATED_TOPIC_ID, 0, 7);
        when(transactions.prepare(ID)).thenReturn(false);
        when(transactions.prepare(recreated)).thenReturn(true);
        doThrow(new AccountNotFoundException()).when(handler).handle(any());

        processor.process(record());

        verify(recovery).recoverCommand(any(), eq(recreated), eq(TransferDltErrorCode.ACCOUNT_NOT_FOUND), eq(1));
    }

    @Test void topicIdLookupFailureStopsBeforeAnyStateRow() throws Exception {
        var unavailable = new TransferRecordProcessor(handler, lookup, audits, recovery, mapper, "settlement",
                transactions, new KafkaTopicIds(topic -> { throw new IllegalStateException("broker unavailable"); }),
                clock::get, pause);
        assertThatThrownBy(() -> unavailable.process(record())).isInstanceOf(IllegalStateException.class)
                .hasMessage("broker unavailable");
        verifyNoInteractions(transactions, audits, handler, recovery);
    }

    private ConsumerRecord<byte[], byte[]> record() throws Exception {
        return new ConsumerRecord<>("transfer-command", 0, 7, new byte[]{49}, mapper.writeValueAsBytes(command));
    }
    private RuntimeException transientFailure(String state) {
        return new RuntimeException(new SQLException("database error", state));
    }

    @Test void trailingJsonIsRecoveredAsTheUnmodifiedRawMessageWithoutSettlement() {
        byte[] raw = (mapper.writeValueAsString(command) + " {}").getBytes(StandardCharsets.UTF_8);
        var original = new ConsumerRecord<>("transfer-command", 0, 7, new byte[]{49}, raw);

        processor.process(original);

        verify(recovery).recoverRaw(same(original), eq(ID),
                eq(TransferDltErrorCode.INVALID_MESSAGE), isNull(), eq(1));
        verify(transactions, never()).settle(any(), any(), any());
        verifyNoInteractions(handler, lookup, pause);
    }

    @Test void decoderConfigurationFailureStopsInsteadOfPublishingAnInvalidMessage() {
        var brokenMapper = mock(JsonMapper.class);
        var reader = mock(tools.jackson.databind.ObjectReader.class);
        when(brokenMapper.readerFor(TransferCommand.class)).thenReturn(reader);
        when(reader.with(tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS))
                .thenReturn(reader);
        when(reader.readValue(any(byte[].class))).thenThrow(
                tools.jackson.databind.exc.InvalidDefinitionException.from(
                        (tools.jackson.core.JsonParser) null, "decoder configuration",
                        mapper.constructType(TransferCommand.class)));
        var brokenProcessor = new TransferRecordProcessor(handler, lookup, audits, recovery,
                brokenMapper, "settlement", transactions, topicIds, clock::get, pause);

        assertThatThrownBy(() -> brokenProcessor.process(record()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Transfer command decoder is misconfigured");

        verify(transactions, never()).settle(any(), any(), any());
        verifyNoInteractions(handler, recovery, lookup, pause);
    }

    @Test void normalSuccessReadsMarkersBeforeSettlement() throws Exception {
        processor.process(record());
        var order = inOrder(audits, handler);
        order.verify(audits).findMessage("settlement", "transfer-command", TOPIC_ID, 0, 7L, "FINAL_FAILURE");
        order.verify(audits).findMessage("settlement", "transfer-command", TOPIC_ID, 0, 7L, "DLT_PUBLISHED");
        order.verify(handler).handle(command);
        verifyNoInteractions(recovery, lookup, pause);
    }
    @Test void retriesInSameSessionThenSucceeds() throws Exception {
        doThrow(transientFailure("40P01")).doThrow(transientFailure("40001")).doNothing().when(handler).handle(command);
        processor.process(record());
        verify(handler, times(3)).handle(command);
        verify(pause, times(2)).sleep(Duration.ofSeconds(1));
        verifyNoInteractions(recovery);
    }
    @Test void exhaustionRecoversExactlyOnceAfterThreeAttempts() throws Exception {
        doThrow(transientFailure("40P01")).when(handler).handle(command);
        processor.process(record());
        verify(handler, times(3)).handle(command);
        verify(recovery).recoverCommand(any(), eq(ID), eq(TransferDltErrorCode.RETRIES_EXHAUSTED), eq(3));
    }
    @Test void sqlClassificationTakesPriorityOverBusinessWrapperCode() throws Exception {
        var failure = new AccountNotFoundException();
        failure.initCause(new SQLException("deadlock", "40P01"));
        doThrow(failure).when(handler).handle(command);
        processor.process(record());
        verify(handler, times(3)).handle(command);
        verify(recovery).recoverCommand(any(), eq(ID), eq(TransferDltErrorCode.RETRIES_EXHAUSTED), eq(3));
    }
    @Test void businessFailureDoesNotRetry() throws Exception {
        doThrow(new AccountNotFoundException()).when(handler).handle(command);
        processor.process(record());
        verify(handler).handle(command);
        verify(recovery).recoverCommand(any(), eq(ID), eq(TransferDltErrorCode.ACCOUNT_NOT_FOUND), eq(1));
        verifyNoInteractions(pause);
    }
    @Test void uncertainCommitWithMatchingCompletedTransferSucceeds() throws Exception {
        doThrow(new TransactionSystemException("unknown outcome")).when(handler).handle(command);
        when(lookup.find(command)).thenReturn(CompletedTransferLookup.Result.MATCH);
        processor.process(record());
        verify(lookup).find(command);
        verifyNoInteractions(recovery);
    }
    @Test void uncertainCommitWithoutCompletedTransferStops() throws Exception {
        doThrow(new TransactionSystemException("unknown outcome")).when(handler).handle(command);
        when(lookup.find(command)).thenReturn(CompletedTransferLookup.Result.ABSENT);
        assertThatThrownBy(() -> processor.process(record())).hasMessageContaining("uncertain");
        verifyNoInteractions(recovery);
    }
    @Test void completedPayloadConflictRecovers() throws Exception {
        doThrow(new TransactionSystemException("unknown outcome")).when(handler).handle(command);
        when(lookup.find(command)).thenReturn(CompletedTransferLookup.Result.CONFLICT);
        processor.process(record());
        verify(recovery).recoverCommand(any(), eq(ID), eq(TransferDltErrorCode.REQUEST_CONFLICT), eq(1));
    }
    @Test void namedUniqueConstraintRoutesToLookupInsteadOfRetryOrFailureAudit() throws Exception {
        var constraint = new org.hibernate.exception.ConstraintViolationException("duplicate",
                new SQLException("duplicate", "23505"), "uk_account_transfer_request_id");
        doThrow(new org.springframework.dao.DataIntegrityViolationException("insert failed", constraint))
                .when(handler).handle(command);
        when(lookup.find(command)).thenReturn(CompletedTransferLookup.Result.MATCH);
        processor.process(record());
        verify(handler).handle(command);
        verify(lookup).find(command);
        verifyNoInteractions(recovery, pause);
    }
    @Test void unrecognizedUniqueConstraintCannotBecomeDuplicateSuccess() throws Exception {
        var constraint = new org.hibernate.exception.ConstraintViolationException("duplicate",
                new SQLException("duplicate", "23505"), "unknown_constraint");
        doThrow(constraint).when(handler).handle(command);
        assertThatThrownBy(() -> processor.process(record())).isSameAs(constraint);
        verifyNoInteractions(lookup, recovery, pause);
    }
    @Test void unknownFailureStops() throws Exception {
        var failure = new IllegalStateException("unexpected");
        doThrow(failure).when(handler).handle(command);
        assertThatThrownBy(() -> processor.process(record())).isSameAs(failure);
        verifyNoInteractions(recovery, pause);
    }
    @Test void malformedJsonAndTombstoneRecoverRawBytes() {
        for (byte[] value : new byte[][] {"{bad".getBytes(StandardCharsets.UTF_8), null,
                "null".getBytes(StandardCharsets.UTF_8), "{}".getBytes(StandardCharsets.UTF_8)}) {
            var record = new ConsumerRecord<byte[], byte[]>("transfer-command", 0, 7, null, value);
            processor.process(record);
            verify(recovery).recoverRaw(same(record), eq(ID), eq(TransferDltErrorCode.INVALID_MESSAGE), isNull(), eq(1));
        }
        verifyNoInteractions(handler);
    }
    @Test void malformedKeyPreservesBothRawParts() throws Exception {
        var record = new ConsumerRecord<>("transfer-command", 0, 7, new byte[]{(byte) 0xff}, mapper.writeValueAsBytes(command));
        processor.process(record);
        verify(recovery).recoverRaw(same(record), eq(ID), eq(TransferDltErrorCode.INVALID_MESSAGE), isNull(), eq(1));
        verifyNoInteractions(handler);
    }
    @Test void existingFailureSkipsSettlementAndResumesRecovery() throws Exception {
        when(audits.findMessage("settlement", "transfer-command", TOPIC_ID, 0, 7L, "FINAL_FAILURE"))
                .thenReturn(Optional.of(mock(AuditLog.class)));
        var record = record();
        processor.process(record);
        verify(recovery).recoverRaw(same(record), eq(ID), any(), isNull(), eq(1));
        verifyNoInteractions(handler);
    }
    @Test void orphanConfirmationStopsBeforeSettlement() throws Exception {
        when(audits.findMessage("settlement", "transfer-command", TOPIC_ID, 0, 7L, "DLT_PUBLISHED"))
                .thenReturn(Optional.of(mock(AuditLog.class)));
        assertThatThrownBy(() -> processor.process(record())).hasMessageContaining("without a final failure");
        verifyNoInteractions(handler, recovery);
    }
    @Test void auditLookupFailureStopsBeforeSettlement() throws Exception {
        when(audits.findMessage(anyString(), anyString(), anyString(), anyInt(), anyLong(), anyString()))
                .thenThrow(new IllegalStateException("audit unavailable"));
        assertThatThrownBy(() -> processor.process(record())).hasMessage("audit unavailable");
        verifyNoInteractions(handler, recovery);
    }
    @Test void recoveryFailureEscapesWithoutRestartingRetryLoop() throws Exception {
        doThrow(new AccountNotFoundException()).when(handler).handle(command);
        when(recovery.recoverCommand(any(), any(), any(), anyInt())).thenThrow(new IllegalStateException("DLT unavailable"));
        assertThatThrownBy(() -> processor.process(record())).hasMessage("DLT unavailable");
        verify(handler).handle(command);
    }
    @Test void interruptedPauseRestoresFlagAndDoesNotRecover() throws Exception {
        doThrow(transientFailure("40P01")).when(handler).handle(command);
        doThrow(new InterruptedException()).when(pause).sleep(any());
        assertThatThrownBy(() -> processor.process(record())).hasMessageContaining("interrupted");
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
        verifyNoInteractions(recovery);
    }
    @Test void expiredBudgetDoesNotStartAnotherAttempt() throws Exception {
        doAnswer(invocation -> { clock.set(Duration.ofSeconds(110).toNanos()); throw transientFailure("40P01"); })
                .when(handler).handle(command);
        assertThatThrownBy(() -> processor.process(record())).hasMessageContaining("budget");
        verify(handler).handle(command);
        verifyNoInteractions(recovery);
    }

    @Test void slowAuditLookupConsumesBudgetBeforeFirstSettlement() throws Exception {
        when(audits.findMessage(anyString(), anyString(), anyString(), anyInt(), anyLong(), anyString()))
                .thenAnswer(invocation -> {
                    clock.set(Duration.ofSeconds(106).toNanos());
                    return Optional.empty();
                });
        assertThatThrownBy(() -> processor.process(record())).hasMessageContaining("budget");
        verifyNoInteractions(handler, lookup, recovery);
    }

    @Test void uncertainOutcomeLookupFailureDoesNotBecomeFinalFailure() throws Exception {
        doThrow(new TransactionSystemException("unknown outcome")).when(handler).handle(command);
        when(lookup.find(command)).thenThrow(new IllegalStateException("lookup unavailable"));
        assertThatThrownBy(() -> processor.process(record())).hasMessage("lookup unavailable");
        verify(handler).handle(command);
        verifyNoInteractions(recovery, pause);
    }

    @Test void successfulCallBeyondBudgetIsNotRetroactivelyTurnedIntoFailure() throws Exception {
        doAnswer(invocation -> {
            clock.set(Duration.ofSeconds(130).toNanos());
            return null;
        }).when(handler).handle(command);
        processor.process(record());
        verify(handler).handle(command);
        verifyNoInteractions(recovery, lookup);
    }

    @Test void redeliveryStartsNewRetrySessionAfterInterruptedAttempt() throws Exception {
        doThrow(transientFailure("40P01")).when(handler).handle(command);
        doThrow(new InterruptedException()).doNothing().when(pause).sleep(any());
        assertThatThrownBy(() -> processor.process(record())).hasMessageContaining("interrupted");
        assertThat(Thread.interrupted()).isTrue();
        processor.process(record());
        verify(handler, times(4)).handle(command);
        verify(recovery).recoverCommand(any(), eq(ID), eq(TransferDltErrorCode.RETRIES_EXHAUSTED), eq(3));
    }
}
