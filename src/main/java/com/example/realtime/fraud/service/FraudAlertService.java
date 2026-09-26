package com.example.realtime.fraud.service;

import com.example.realtime.fraud.aggregation.FdsWindowSnapshot;
import com.example.realtime.fraud.domain.FraudAlert;
import com.example.realtime.fraud.repository.FraudAlertRepository;
import com.example.realtime.fraud.rule.FdsRuleEvaluation.RuleResult;
import com.example.realtime.fraud.rule.FdsRuleEvaluator;
import com.example.realtime.transfer.domain.TransferStatus;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Persists matched rules only. Does not complete FDS or send notifications. */
public class FraudAlertService {
    private final FraudAlertRepository alerts;
    private final AccountTransferRepository transfers;
    private final FdsRuleEvaluator evaluator;
    private final FdsAlertProperties scores;
    private final ObjectMapper mapper;

    public FraudAlertService(FraudAlertRepository alerts, AccountTransferRepository transfers,
                             FdsRuleEvaluator evaluator, FdsAlertProperties scores, ObjectMapper mapper) {
        this.alerts = alerts;
        this.transfers = transfers;
        this.evaluator = evaluator;
        this.scores = scores;
        this.mapper = mapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public List<FraudAlert> saveMatches(FdsWindowSnapshot snapshot) {
        return persistMatches(snapshot);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public List<FraudAlert> saveMatchesInCurrentTransaction(FdsWindowSnapshot snapshot) {
        return persistMatches(snapshot);
    }

    private List<FraudAlert> persistMatches(FdsWindowSnapshot snapshot) {
        var evaluation = evaluator.evaluate(snapshot);
        var transfer = transfers.findById(snapshot.transferId())
                .orElseThrow(() -> new IllegalStateException("FDS transfer not found"));
        if (transfer.getStatus() != TransferStatus.COMPLETED || transfer.getCompletedAt() == null
                || !Objects.equals(transfer.getSourceAccount().getId(), snapshot.sourceAccountId())
                || !transfer.getCompletedAt().truncatedTo(ChronoUnit.MILLIS).equals(snapshot.evaluatedAt())) {
            throw new IllegalStateException("FDS snapshot does not match completed transfer");
        }

        List<FraudAlert> saved = new ArrayList<>();
        for (RuleResult rule : evaluation.matches()) {
            alerts.insertIfAbsent(snapshot.transferId(), snapshot.sourceAccountId(), rule.code().name(),
                    scores.score(rule.code()), evidence(snapshot, rule));
            // A fresh READ_COMMITTED statement sees the winning row after a concurrent insert.
            var alert = alerts.findByTransfer_IdAndRuleCode(snapshot.transferId(), rule.code().name())
                    .orElseThrow(() -> new IllegalStateException("FDS alert missing after insert"));
            if (!Objects.equals(alert.getAccount().getId(), snapshot.sourceAccountId())) {
                throw new IllegalStateException("Existing FDS alert account mismatch");
            }
            saved.add(alert);
        }
        return List.copyOf(saved);
    }

    private String evidence(FdsWindowSnapshot snapshot, RuleResult rule) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("schemaVersion", 1);
        values.put("transferId", snapshot.transferId());
        values.put("sourceAccountId", snapshot.sourceAccountId());
        values.put("ruleCode", rule.code().name());
        values.put("decision", rule.decision().name());
        values.put("operator", ">=");
        // Decimal strings preserve exact values even in clients using IEEE-754 numbers.
        values.put("observedValue", rule.observedValue().toPlainString());
        values.put("threshold", rule.threshold().toPlainString());
        values.put("window", rule.window().toString());
        values.put("evaluatedAt", snapshot.evaluatedAt().toString());
        values.put("observedAt", snapshot.observedAt().toString());
        values.put("historyStartedAt", snapshot.historyStartedAt().toString());
        values.put("historyStatus", snapshot.historyStatus().name());
        values.put("riskScore", scores.score(rule.code()));
        try {
            return mapper.writeValueAsString(values);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Cannot serialize FDS evidence", ex);
        }
    }
}
