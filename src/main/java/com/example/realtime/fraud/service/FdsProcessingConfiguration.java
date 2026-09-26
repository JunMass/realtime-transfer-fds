package com.example.realtime.fraud.service;

import com.example.realtime.fraud.aggregation.RedisFdsWindowStore;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.fds.aggregation.enabled", havingValue = "true")
public class FdsProcessingConfiguration {
    @Bean
    FdsStateService fdsStateService(AccountTransferRepository transfers, FraudAlertService alerts) {
        return new FdsStateService(transfers, alerts);
    }

    @Bean
    FdsProcessingService fdsProcessingService(FdsStateService states, RedisFdsWindowStore windows) {
        return new FdsProcessingService(states, windows);
    }
}
