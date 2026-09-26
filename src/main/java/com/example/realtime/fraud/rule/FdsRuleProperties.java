package com.example.realtime.fraud.rule;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import java.math.BigDecimal;
import java.math.RoundingMode;

@ConfigurationProperties("app.fds.rules")
public record FdsRuleProperties(@DefaultValue("5") int frequencyThreshold,
                                @DefaultValue("5000000.00") BigDecimal amountThreshold,
                                @DefaultValue("4") int recipientThreshold) {
    public FdsRuleProperties {
        if (frequencyThreshold <= 0 || recipientThreshold <= 0 || amountThreshold == null
                || amountThreshold.signum() <= 0 || amountThreshold.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("FDS thresholds must be positive; money supports at most two decimals");
        }
        amountThreshold = amountThreshold.setScale(2, RoundingMode.UNNECESSARY);
    }
}
