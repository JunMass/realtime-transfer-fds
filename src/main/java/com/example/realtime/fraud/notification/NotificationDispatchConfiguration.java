package com.example.realtime.fraud.notification;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@Import(NotificationWorkerConfiguration.class)
@ConditionalOnProperty(name = {"app.notification.enabled", "app.notification.dispatch.enabled"}, havingValue = "true")
public class NotificationDispatchConfiguration {
    @Bean NotificationCandidates notificationCandidates(JdbcTemplate jdbc, NotificationProperties policy) {
        return new NotificationCandidates(jdbc, policy);
    }
    @Bean NotificationScheduler notificationScheduler(NotificationCandidates candidates,
            NotificationDispatchService dispatcher, NotificationProperties policy, NotificationStateService states) {
        return new NotificationScheduler(candidates, dispatcher, policy, states);
    }
}
