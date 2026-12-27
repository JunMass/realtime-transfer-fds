package com.example.realtime.fraud.notification;

import com.example.realtime.fraud.domain.FraudAlert;
import com.example.realtime.transfer.domain.AccountTransfer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.time.Instant;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SlackMessageFormatterTest {
    final SlackMessageFormatter formatter = new SlackMessageFormatter();

    FraudAlert alert(Map<String, Object> evidence) {
        var alert = mock(FraudAlert.class);
        var transfer = mock(AccountTransfer.class);
        when(alert.getId()).thenReturn(15L);
        when(alert.getTransfer()).thenReturn(transfer);
        when(transfer.getId()).thenReturn(42L);
        when(alert.getRuleCode()).thenReturn("HIGH_AMOUNT_SUM");
        when(alert.getRiskScore()).thenReturn(60);
        when(alert.getCreatedAt()).thenReturn(Instant.parse("2026-09-29T10:00:00Z"));
        when(alert.getEvidence()).thenReturn(evidence);
        return alert;
    }

    @Test void formatsOnlyAllowedFieldsAndDoesNotChangeState() {
        var alert = alert(Map.of("historyStatus", "AVAILABLE", "secret", "do-not-send",
                "accountNumber", "110-123456", "observedValue", "999999"));
        assertThat(formatter.format(alert)).isEqualTo("""
                [이상거래 규칙 탐지]
                알림 ID: 15
                거래 ID: 42
                규칙: HIGH_AMOUNT_SUM
                위험 점수: 60
                탐지 시각: 2026-09-29T10:00:00Z
                이력 상태: AVAILABLE
                규칙 탐지 결과이며 사기 확정이 아닙니다. 위험 점수는 사기 확률이 아닙니다.
                """);
        verify(alert, never()).getAccount();
        assertThat(formatter.format(alert)).doesNotContain("do-not-send", "110-123456", "999999");
    }

    @Test void warmingUpExplicitlyShowsInsufficientHistory() {
        assertThat(formatter.format(alert(Map.of("historyStatus", "WARMING_UP"))))
                .contains("WARMING_UP (이력 부족)");
    }

    @Test void databaseVerifiedShowsTheDatabaseCheck() {
        assertThat(formatter.format(alert(Map.of("historyStatus", "DATABASE_VERIFIED"))))
                .contains("이력 상태: DATABASE_VERIFIED (DB 대조 확인)");
    }

    @ParameterizedTest @ValueSource(strings = {"DATABASE_REBUILT", "INCOMPLETE"})
    void showsTheActualHistoryCheck(String status) {
        assertThat(formatter.format(alert(Map.of("historyStatus", status)))).contains(status);
    }

    @Test void missingUnknownAndNonStringHistoryAreNeverAssumedAvailable() {
        for (var evidence : java.util.List.<Map<String, Object>>of(Map.of(),
                Map.of("historyStatus", "<@everyone>secret"), Map.of("historyStatus", 123))) {
            assertThat(formatter.format(alert(evidence))).contains("UNKNOWN (이력 상태 확인 불가)")
                    .doesNotContain("AVAILABLE", "<@everyone>", "secret");
        }
        assertThat(formatter.format(alert(null))).contains("UNKNOWN");
    }

    @ParameterizedTest @ValueSource(strings = {"HIGH_FREQUENCY", "HIGH_AMOUNT_SUM", "MANY_DISTINCT_RECIPIENTS"})
    void acceptsAllCurrentRules(String rule) {
        var alert = alert(Map.of());
        when(alert.getRuleCode()).thenReturn(rule);
        assertThat(formatter.format(alert)).contains("규칙: " + rule);
    }

    @ParameterizedTest @ValueSource(strings = {"<@everyone>", "https://example.invalid/secret", "UNKNOWN", ""})
    void rejectsUnknownRulesWithoutEchoingInput(String rule) {
        var alert = alert(Map.of());
        when(alert.getRuleCode()).thenReturn(rule);
        assertThatThrownBy(() -> formatter.format(alert)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unsupported alert rule");
    }

    @Test void rejectsMissingPersistedMetadata() {
        assertThatThrownBy(() -> formatter.format(null)).isInstanceOf(NullPointerException.class);
        var alert = alert(Map.of());
        when(alert.getId()).thenReturn(null);
        assertThatThrownBy(() -> formatter.format(alert)).isInstanceOf(IllegalArgumentException.class);
        when(alert.getId()).thenReturn(15L);
        when(alert.getCreatedAt()).thenReturn(null);
        assertThatThrownBy(() -> formatter.format(alert)).isInstanceOf(IllegalArgumentException.class);
        when(alert.getCreatedAt()).thenReturn(Instant.EPOCH);
        when(alert.getTransfer().getId()).thenReturn(0L);
        assertThatThrownBy(() -> formatter.format(alert)).isInstanceOf(IllegalArgumentException.class);
    }
}
