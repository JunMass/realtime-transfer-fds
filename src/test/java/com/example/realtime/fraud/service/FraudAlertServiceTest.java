package com.example.realtime.fraud.service;

import com.example.realtime.account.domain.Account;
import com.example.realtime.fraud.aggregation.FdsWindowSnapshot;
import com.example.realtime.fraud.domain.FraudAlert;
import com.example.realtime.fraud.repository.FraudAlertRepository;
import com.example.realtime.fraud.rule.FdsRuleEvaluator;
import com.example.realtime.fraud.rule.FdsRuleProperties;
import com.example.realtime.transfer.domain.AccountTransfer;
import com.example.realtime.transfer.domain.TransferStatus;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.annotation.*;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FraudAlertServiceTest {
    private final FraudAlertRepository alerts = mock(FraudAlertRepository.class);
    private final AccountTransferRepository transfers = mock(AccountTransferRepository.class);
    private final AccountTransfer transfer = mock(AccountTransfer.class);
    private final Account account = mock(Account.class);
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final Instant time = Instant.parse("2026-09-26T00:10:00Z");
    private final FraudAlertService service = new FraudAlertService(alerts, transfers,
            new FdsRuleEvaluator(new FdsRuleProperties(5, new BigDecimal("5000000.00"), 4)),
            new FdsAlertProperties(40, 60, 50), mapper);

    @BeforeEach void completedTransfer() {
        when(transfers.findById(1L)).thenReturn(Optional.of(transfer));
        when(transfer.getStatus()).thenReturn(TransferStatus.COMPLETED);
        when(transfer.getSourceAccount()).thenReturn(account);
        when(account.getId()).thenReturn(2L);
        when(transfer.getCompletedAt()).thenReturn(time.plusNanos(123000));
        when(alerts.findByTransfer_IdAndRuleCode(eq(1L), anyString())).thenAnswer(call ->
                Optional.of(FraudAlert.open(transfer, account, call.getArgument(1), 40, Map.of())));
    }

    @Test void persistsAllMatchesWithExactEvidence() throws Exception {
        var result = service.saveMatches(snapshot(5, "999999999999999999.99", 4, false));
        assertThat(result).hasSize(3);
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(alerts).insertIfAbsent(eq(1L), eq(2L), eq("HIGH_AMOUNT_SUM"), eq(60), json.capture());
        var evidence = mapper.readTree(json.getValue());
        assertThat(evidence.path("observedValue").asString()).isEqualTo("999999999999999999.99");
        assertThat(evidence.path("threshold").asString()).isEqualTo("5000000.00");
        assertThat(evidence.path("window").asString()).isEqualTo("PT10M");
        assertThat(evidence.path("historyStatus").asString()).isEqualTo("AVAILABLE");
        assertThat(evidence.path("evaluatedAt").asString()).isEqualTo(time.toString());
        assertThat(evidence.path("schemaVersion").asInt()).isEqualTo(1);
        verify(alerts).insertIfAbsent(eq(1L), eq(2L), eq("HIGH_FREQUENCY"), eq(40), anyString());
        verify(alerts).insertIfAbsent(eq(1L), eq(2L), eq("MANY_DISTINCT_RECIPIENTS"), eq(50), anyString());
        assertThatThrownBy(result::clear).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test void replayPreservesFirstEvidenceAndScore() {
        var original = FraudAlert.open(transfer, account, "HIGH_FREQUENCY", 17, Map.of("observedValue", "5"));
        when(alerts.findByTransfer_IdAndRuleCode(1L, "HIGH_FREQUENCY")).thenReturn(Optional.of(original));
        when(alerts.insertIfAbsent(anyLong(), anyLong(), anyString(), anyInt(), anyString())).thenReturn(0);
        assertThat(service.saveMatches(snapshot(9, "10", 1, false))).containsExactly(original);
        assertThat(original.getRiskScore()).isEqualTo(17);
        assertThat(original.getEvidence()).containsEntry("observedValue", "5");
        verify(alerts, never()).save(any());
    }

    @Test void warmupSavesMatchesWithoutChangingTransfer() throws Exception {
        assertThat(service.saveMatches(snapshot(5, "10", 1, true))).hasSize(1);
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(alerts).insertIfAbsent(eq(1L), eq(2L), eq("HIGH_FREQUENCY"), eq(40), json.capture());
        assertThat(mapper.readTree(json.getValue()).path("historyStatus").asString()).isEqualTo("WARMING_UP");
        verify(transfers, never()).save(any());
        verify(transfer, never()).complete(org.mockito.ArgumentMatchers.any());
    }

    @Test void noMatchesDoesNotWrite() {
        assertThat(service.saveMatches(snapshot(1, "10", 1, true))).isEmpty();
        assertThat(service.saveMatches(snapshot(1, "10", 1, false))).isEmpty();
        verifyNoInteractions(alerts);
    }

    @Test void missingOrIncompleteTransferIsRejected() {
        when(transfers.findById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.saveMatches(snapshot(5, "10", 1, false))).isInstanceOf(IllegalStateException.class);
        when(transfers.findById(1L)).thenReturn(Optional.of(transfer));
        when(transfer.getStatus()).thenReturn(TransferStatus.REQUESTED);
        assertThatThrownBy(() -> service.saveMatches(snapshot(5, "10", 1, false))).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(alerts);
    }

    @Test void accountOrCompletionTimeMismatchIsRejected() {
        when(account.getId()).thenReturn(99L);
        assertThatThrownBy(() -> service.saveMatches(snapshot(5, "10", 1, false))).isInstanceOf(IllegalStateException.class);
        when(account.getId()).thenReturn(2L);
        when(transfer.getCompletedAt()).thenReturn(time.minusMillis(1));
        assertThatThrownBy(() -> service.saveMatches(snapshot(5, "10", 1, false))).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(alerts);
    }

    @Test void databaseFailureIsNotSwallowedAsDuplicate() {
        var failure = new org.springframework.dao.DataIntegrityViolationException("failure");
        when(alerts.insertIfAbsent(anyLong(), anyLong(), anyString(), anyInt(), anyString())).thenThrow(failure);
        assertThatThrownBy(() -> service.saveMatches(snapshot(5, "10", 1, false))).isSameAs(failure);
        verify(alerts, never()).findByTransfer_IdAndRuleCode(anyLong(), anyString());
    }

    @Test void missingOrMismatchedWinningAlertIsRejected() {
        when(alerts.findByTransfer_IdAndRuleCode(1L, "HIGH_FREQUENCY")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.saveMatches(snapshot(5, "10", 1, false))).isInstanceOf(IllegalStateException.class);
        Account other = mock(Account.class);
        when(other.getId()).thenReturn(99L);
        when(alerts.findByTransfer_IdAndRuleCode(1L, "HIGH_FREQUENCY")).thenReturn(Optional.of(
                FraudAlert.open(transfer, other, "HIGH_FREQUENCY", 40, Map.of())));
        assertThatThrownBy(() -> service.saveMatches(snapshot(5, "10", 1, false))).isInstanceOf(IllegalStateException.class);
    }

    @Test void declaresSeparateWriteTransaction() throws Exception {
        var tx = FraudAlertService.class.getMethod("saveMatches", FdsWindowSnapshot.class).getAnnotation(Transactional.class);
        assertThat(tx.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(tx.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        assertThat(tx.timeout()).isEqualTo(10);
        assertThat(tx.readOnly()).isFalse();
    }

    @Test void scoresBindDefaultsAndOverridesAndRejectInvalidRange() {
        var context = new ApplicationContextRunner().withUserConfiguration(ScoreConfig.class);
        context.run(c -> assertThat(c.getBean(FdsAlertProperties.class)).isEqualTo(new FdsAlertProperties(40, 60, 50)));
        context.withPropertyValues("app.fds.alert.frequency-score=80").run(c ->
                assertThat(c.getBean(FdsAlertProperties.class)).isEqualTo(new FdsAlertProperties(80, 60, 50)));
        context.withPropertyValues("app.fds.alert.amount-score=101").run(c -> assertThat(c).hasFailed());
        assertThatThrownBy(() -> new FdsAlertProperties(-1, 60, 50)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void alertBeanRequiresExplicitEnablement() {
        var context = new ApplicationContextRunner().withUserConfiguration(FdsAlertConfiguration.class)
                .withBean(FraudAlertRepository.class, () -> alerts)
                .withBean(AccountTransferRepository.class, () -> transfers)
                .withBean(JsonMapper.class, () -> mapper)
                .withBean(FdsRuleEvaluator.class, () -> new FdsRuleEvaluator(
                        new FdsRuleProperties(5, new BigDecimal("5000000.00"), 4)));
        context.run(c -> assertThat(c).doesNotHaveBean(FraudAlertService.class));
        context.withPropertyValues("app.fds.aggregation.enabled=true")
                .run(c -> assertThat(c).hasSingleBean(FraudAlertService.class));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(FdsAlertProperties.class)
    static class ScoreConfig { }

    private FdsWindowSnapshot snapshot(int count, String amount, int recipients, boolean warmup) {
        return new FdsWindowSnapshot(1, 2, time, time.plusSeconds(1), warmup ? time.minusSeconds(30) : time.minusSeconds(600),
                warmup ? FdsWindowSnapshot.HistoryStatus.WARMING_UP : FdsWindowSnapshot.HistoryStatus.AVAILABLE,
                count, new BigDecimal(amount), recipients, Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofMinutes(10),
                java.util.Set.of(1L));
    }
}
