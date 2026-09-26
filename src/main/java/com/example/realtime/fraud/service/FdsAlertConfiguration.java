package com.example.realtime.fraud.service;

import com.example.realtime.fraud.repository.FraudAlertRepository;
import com.example.realtime.fraud.rule.FdsRuleEvaluator;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(FdsAlertProperties.class)
@ConditionalOnProperty(name = "app.fds.aggregation.enabled", havingValue = "true")
public class FdsAlertConfiguration {
    @Bean
    FraudAlertService fraudAlertService(FraudAlertRepository alerts, AccountTransferRepository transfers,
                                       FdsRuleEvaluator evaluator, FdsAlertProperties scores, ObjectMapper mapper) {
        return new FraudAlertService(alerts, transfers, evaluator, scores, mapper);
    }
}
