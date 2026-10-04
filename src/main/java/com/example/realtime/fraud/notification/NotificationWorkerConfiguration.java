package com.example.realtime.fraud.notification;

import com.example.realtime.fraud.repository.*;
import org.springframework.context.annotation.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.notification.enabled", havingValue = "true")
public class NotificationWorkerConfiguration {
    @Bean NotificationStateService notificationStateService(FraudAlertRepository alerts,
            NotificationDestinationRepository destinations, JdbcTemplate jdbc,
            NotificationProperties policy, SlackMessageFormatter formatter) {
        return new NotificationStateService(alerts, destinations, jdbc, policy, formatter);
    }
    @Bean NotificationDispatchService notificationDispatchService(NotificationStateService states, SlackWebhookClient client) {
        return new NotificationDispatchService(states, client);
    }
}
