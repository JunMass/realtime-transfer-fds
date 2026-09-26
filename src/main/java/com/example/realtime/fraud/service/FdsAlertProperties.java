package com.example.realtime.fraud.service;

import com.example.realtime.fraud.rule.FdsRuleEvaluation.RuleCode;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Educational severity scores, not estimated fraud probabilities. */
@ConfigurationProperties("app.fds.alert")
public record FdsAlertProperties(@DefaultValue("40") int frequencyScore,
                                 @DefaultValue("60") int amountScore,
                                 @DefaultValue("50") int recipientScore) {
    public FdsAlertProperties {
        for (int score : new int[]{frequencyScore, amountScore, recipientScore}) {
            if (score < 0 || score > 100) {
                throw new IllegalArgumentException("FDS risk scores must be between 0 and 100");
            }
        }
    }

    public int score(RuleCode code) {
        return switch (code) {
            case HIGH_FREQUENCY -> frequencyScore;
            case HIGH_AMOUNT_SUM -> amountScore;
            case MANY_DISTINCT_RECIPIENTS -> recipientScore;
        };
    }
}
