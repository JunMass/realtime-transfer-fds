package com.example.realtime.fraud.notification;

import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.*;

class SlackNotificationConfigurationTest {
    final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(NotificationConfiguration.class, SlackNotificationConfiguration.class)
            .withBean(JsonMapper.class, () -> JsonMapper.builder().build());

    @Test void disabledNeedsNoSecretAndCreatesNoClient() {
        context.withPropertyValues("app.notification.enabled=false", "SLACK_WEBHOOK_URL=invalid-secret")
                .run(c -> {
                    assertThat(c).hasNotFailed();
                    assertThat(c).doesNotHaveBean(SlackWebhookClient.class);
                });
    }
    @Test void enabledWithInvalidSecretFailsWithoutEchoOrCauseLeak() {
        context.withPropertyValues("app.notification.enabled=true", "SLACK_WEBHOOK_URL=invalid-secret")
                .run(c -> {
                    assertThat(c).hasFailed();
                    assertThat(c.getStartupFailure()).hasStackTraceContaining("Invalid Slack webhook configuration")
                            .hasStackTraceContaining("IllegalArgumentException");
                    assertThat(stack(c.getStartupFailure())).doesNotContain("invalid-secret");
                });
    }
    @Test void enabledCreatesClientWithoutSendingOrStartingScheduler() {
        context.withPropertyValues("app.notification.enabled=true", "SLACK_WEBHOOK_URL=" + SlackWebhookEndpointTest.URL)
                .run(c -> {
                    assertThat(c).hasNotFailed();
                    assertThat(c).hasSingleBean(SlackWebhookClient.class).hasSingleBean(SlackMessageFormatter.class);
                    assertThat(c).doesNotHaveBean(org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor.class);
                });
    }
    private String stack(Throwable failure) {
        var writer = new java.io.StringWriter();
        failure.printStackTrace(new java.io.PrintWriter(writer));
        return writer.toString();
    }
}
