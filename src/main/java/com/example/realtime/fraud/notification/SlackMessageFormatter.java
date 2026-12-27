package com.example.realtime.fraud.notification;

import com.example.realtime.fraud.domain.FraudAlert;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Formats loaded, persisted alert data only; no repository access or HTTP calls. */
public final class SlackMessageFormatter {
    private static final Set<String> RULES = Set.of(
            "HIGH_FREQUENCY", "HIGH_AMOUNT_SUM", "MANY_DISTINCT_RECIPIENTS");

    public String format(FraudAlert alert) {
        Objects.requireNonNull(alert, "alert");
        var transfer = alert.getTransfer();
        if (alert.getId() == null || alert.getId() <= 0 || transfer == null
                || transfer.getId() == null || transfer.getId() <= 0 || alert.getCreatedAt() == null
                || alert.getRiskScore() < 0 || alert.getRiskScore() > 100) {
            throw new IllegalArgumentException("Persisted alert metadata required");
        }
        String rule = alert.getRuleCode();
        if (rule == null || !RULES.contains(rule)) {
            // Never echo an untrusted rule, mention, link or secret in an exception.
            throw new IllegalArgumentException("Unsupported alert rule");
        }
        return """
                [이상거래 규칙 탐지]
                알림 ID: %s
                거래 ID: %s
                규칙: %s
                위험 점수: %s
                탐지 시각: %s
                이력 상태: %s
                규칙 탐지 결과이며 사기 확정이 아닙니다. 위험 점수는 사기 확률이 아닙니다.
                """.formatted(alert.getId(), transfer.getId(), rule, alert.getRiskScore(),
                alert.getCreatedAt(), historyStatus(alert.getEvidence()));
    }

    private String historyStatus(Map<String, Object> evidence) {
        Object value = evidence == null ? null : evidence.get("historyStatus");
        if ("AVAILABLE".equals(value)) return "AVAILABLE";
        if ("WARMING_UP".equals(value)) return "WARMING_UP (이력 부족)";
        if ("DATABASE_REBUILT".equals(value)) return "DATABASE_REBUILT (DB 집계 보완)";
        if ("INCOMPLETE".equals(value)) return "INCOMPLETE (이력 확인 불가)";
        if ("DATABASE_VERIFIED".equals(value)) return "DATABASE_VERIFIED (DB 대조 확인)";
        return "UNKNOWN (이력 상태 확인 불가)";
    }
}
