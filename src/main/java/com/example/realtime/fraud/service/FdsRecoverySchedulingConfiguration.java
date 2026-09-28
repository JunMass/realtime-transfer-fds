package com.example.realtime.fraud.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(FdsRecoveryProperties.class)
@ConditionalOnProperty(name = {"app.fds.aggregation.enabled", "app.fds.recovery.enabled"}, havingValue = "true")
public class FdsRecoverySchedulingConfiguration {
    @Bean
    FdsRecoveryCandidates fdsRecoveryCandidates(JdbcTemplate jdbc, FdsRecoveryProperties policy) {
        return new FdsRecoveryCandidates(jdbc, policy);
    }

    @Bean
    FdsRecoveryScheduler fdsRecoveryScheduler(FdsRecoveryCandidates candidates,
                                             FdsProcessingService processing, FdsRecoveryProperties policy) {
        return new FdsRecoveryScheduler(candidates, processing, policy);
    }
}
