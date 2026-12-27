package com.example.realtime.fraud.service;

import com.example.realtime.fraud.aggregation.RedisFdsWindowStore;
import com.example.realtime.fraud.aggregation.FdsAggregationProperties;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.fds.aggregation.enabled", havingValue = "true")
public class FdsProcessingConfiguration {
    @Bean
    FdsStateService fdsStateService(AccountTransferRepository transfers, FraudAlertService alerts,
                                  JdbcTemplate jdbc, FdsRecoveryProperties policy, FdsAggregationProperties aggregation) {
        return new FdsStateService(transfers, alerts, jdbc, policy, aggregation.allowedLateness());
    }

    @Bean
    FdsHistoryVerifier fdsHistoryVerifier(JdbcTemplate jdbc) {
        // A full Redis account must still be verifiable. Bound DB work independently.
        return new FdsHistoryVerifier(jdbc, 10_000);
    }

    @Bean
    FdsProcessingService fdsProcessingService(FdsStateService states, RedisFdsWindowStore windows,
            FdsHistoryVerifier history, com.example.realtime.operations.ProcessingMetrics metrics) {
        return new FdsProcessingService(states, windows, history, metrics);
    }
}
