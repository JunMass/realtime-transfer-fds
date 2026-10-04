package com.example.realtime.fraud.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.notification.enabled", havingValue = "true")
public class SlackNotificationConfiguration {
    @Bean SlackMessageFormatter slackMessageFormatter() { return new SlackMessageFormatter(); }

    @Bean(destroyMethod = "close")
    SlackWebhookClient slackWebhookClient(Environment environment, ObjectMapper mapper, NotificationProperties policy) {
        var endpoint = SlackWebhookEndpoint.parse(environment.getProperty("SLACK_WEBHOOK_URL"));
        return new SlackWebhookClient(endpoint, mapper, policy);
    }
}
