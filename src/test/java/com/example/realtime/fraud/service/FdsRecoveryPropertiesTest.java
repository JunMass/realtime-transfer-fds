package com.example.realtime.fraud.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import java.time.Duration;
import java.time.Instant;
import static org.assertj.core.api.Assertions.*;

class FdsRecoveryPropertiesTest {
    final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(FdsRecoveryConfiguration.class);

    @Test void bindsDefaultsAndCountsInitialAttemptInBudget() {
        context.run(c -> {
            var policy = c.getBean(FdsRecoveryProperties.class);
            assertThat(policy.enabled()).isFalse();
            assertThat(policy.scanInterval()).isEqualTo(Duration.ofSeconds(30));
            assertThat(policy.pendingGrace()).isEqualTo(Duration.ofSeconds(30));
            assertThat(policy.leaseDuration()).isEqualTo(Duration.ofSeconds(60));
            assertThat(policy.batchSize()).isEqualTo(20);
            assertThat(policy.maxAttempts()).isEqualTo(3);
            var now = Instant.parse("2026-09-27T00:00:00Z");
            assertThat(policy.nextRetryAt(1, now)).contains(now.plusSeconds(30));
            assertThat(policy.nextRetryAt(2, now)).contains(now.plusSeconds(60));
            assertThat(policy.nextRetryAt(3, now)).isEmpty();
            assertThat(policy.nextRetryAt(4, now)).isEmpty();
            assertThatThrownBy(() -> policy.nextRetryAt(0, now)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> policy.retryDelays().clear()).isInstanceOf(UnsupportedOperationException.class);
        });
    }

    @Test void bindsOverridesWithoutCreatingAProcessorOrScheduler() {
        context.withPropertyValues("app.fds.recovery.enabled=true", "app.fds.recovery.lease-duration=90s",
                "app.fds.recovery.batch-size=5", "app.fds.recovery.max-attempts=2", "app.fds.recovery.retry-delays=10s")
                .run(c -> {
                    var policy = c.getBean(FdsRecoveryProperties.class);
                    assertThat(policy.enabled()).isTrue();
                    assertThat(policy.maxAttempts()).isEqualTo(2);
                    assertThat(policy.retryDelays()).containsExactly(Duration.ofSeconds(10));
                    assertThat(policy.leaseDuration()).isEqualTo(Duration.ofSeconds(90));
                    assertThat(policy.batchSize()).isEqualTo(5);
                    assertThat(c).doesNotHaveBean(FdsProcessingService.class);
                    assertThat(c).doesNotHaveBean(org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor.class);
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"scan-interval=0s", "pending-grace=-1s", "lease-duration=1ns",
            "lease-duration=2d", "batch-size=0", "batch-size=1001", "max-attempts=0",
            "max-attempts=11", "max-attempts=2", "retry-delays=0s,60s"})
    void rejectsInvalidSettings(String setting) {
        context.withPropertyValues("app.fds.recovery." + setting).run(c -> assertThat(c).hasFailed());
    }
}
