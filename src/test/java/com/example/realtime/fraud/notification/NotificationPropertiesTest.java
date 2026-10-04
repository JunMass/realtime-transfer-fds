package com.example.realtime.fraud.notification;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import java.time.Duration;
import java.time.Instant;
import static org.assertj.core.api.Assertions.*;

class NotificationPropertiesTest {
    final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(NotificationConfiguration.class);
    @Test void defaultsBindWithoutSenderOrScheduler() {
        context.run(c -> {
            var p = c.getBean(NotificationProperties.class);
            assertThat(p.enabled()).isFalse();
            assertThat(p.batchSize()).isEqualTo(10);
            assertThat(p.maxAttempts()).isEqualTo(3);
            assertThat(p.scanInterval()).isEqualTo(Duration.ofSeconds(5));
            assertThat(p.leaseDuration()).isEqualTo(Duration.ofSeconds(30));
            assertThat(p.connectTimeout()).isEqualTo(Duration.ofSeconds(2));
            assertThat(p.requestTimeout()).isEqualTo(Duration.ofSeconds(5));
            assertThat(p.minimumSendInterval()).isEqualTo(Duration.ofSeconds(1));
            assertThat(p.nextRetryAt(1, Instant.EPOCH)).contains(Instant.EPOCH.plusSeconds(30));
            assertThat(p.nextRetryAt(2, Instant.EPOCH)).contains(Instant.EPOCH.plusSeconds(120));
            assertThat(p.nextRetryAt(3, Instant.EPOCH)).isEmpty();
            assertThatThrownBy(() -> p.nextRetryAt(0, Instant.EPOCH)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> p.retryDelays().clear()).isInstanceOf(UnsupportedOperationException.class);
            assertThat(c).doesNotHaveBean(org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor.class);
        });
    }
    @ParameterizedTest @ValueSource(strings = {"scan-interval=0s", "lease-duration=1ns", "lease-duration=2d",
            "lease-duration=7s", "connect-timeout=6s", "request-timeout=0s", "minimum-send-interval=999ms",
            "max-attempts=0", "max-attempts=11", "max-attempts=2", "batch-size=0", "batch-size=1001",
            "retry-delays=0s,120s"})
    void invalidConfigurationFailsFast(String setting) {
        context.withPropertyValues("app.notification." + setting).run(c -> assertThat(c).hasFailed());
    }
    @Test void overridesBindWithoutNetworkOrWebhookRequirementAtThisStage() {
        context.withPropertyValues("app.notification.enabled=true", "app.notification.max-attempts=2",
                "app.notification.retry-delays=60s", "app.notification.batch-size=2").run(c -> {
                    assertThat(c).hasNotFailed();
                    assertThat(c.getBean(NotificationProperties.class).maxAttempts()).isEqualTo(2);
                    assertThat(c.getBean(NotificationProperties.class).enabled()).isTrue();
                });
    }
}
