package com.example.realtime.fraud.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import java.time.Duration;
import java.time.Instant;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class FdsRecoverySchedulingConfigurationTest {
    final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(FdsRecoverySchedulingConfiguration.class);

    @Test void disabledByDefaultWithoutSchedulingInfrastructure() {
        runner.run(context -> assertThat(context).hasNotFailed()
                .doesNotHaveBean(FdsRecoveryScheduler.class)
                .doesNotHaveBean(ScheduledAnnotationBeanPostProcessor.class));
    }

    @ParameterizedTest
    @CsvSource({"false,false", "true,false", "false,true"})
    void requiresBothFlags(boolean fds, boolean recovery) {
        runner.withPropertyValues("app.fds.aggregation.enabled=" + fds, "app.fds.recovery.enabled=" + recovery)
                .run(context -> assertThat(context).hasNotFailed()
                        .doesNotHaveBean(FdsRecoveryScheduler.class).doesNotHaveBean(FdsRecoveryCandidates.class)
                        .doesNotHaveBean(ScheduledAnnotationBeanPostProcessor.class));
    }

    @ParameterizedTest
    @CsvSource({"30s,30000", "1500ms,1500"})
    void registersFixedDelayWithoutExecutingTask(String configured, long millis) {
        var jdbc = mock(JdbcTemplate.class);
        var processing = mock(FdsProcessingService.class);
        var timer = mock(TaskScheduler.class);
        when(timer.getClock()).thenReturn(java.time.Clock.systemUTC());
        runner.withBean(JdbcTemplate.class, () -> jdbc)
                .withBean(FdsProcessingService.class, () -> processing)
                .withBean(TaskScheduler.class, () -> timer)
                .withPropertyValues("app.fds.aggregation.enabled=true", "app.fds.recovery.enabled=true",
                        "app.fds.recovery.scan-interval=" + configured)
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(FdsRecoveryScheduler.class)
                            .hasSingleBean(FdsRecoveryCandidates.class);
                    verify(timer).scheduleWithFixedDelay(any(Runnable.class), any(Instant.class), eq(Duration.ofMillis(millis)));
                    // Spring calls JdbcTemplate.afterPropertiesSet on the mock; that is not a query.
                    verify(jdbc, never()).queryForList(anyString(), eq(Long.class), anyLong(), anyString(), anyString(), anyInt());
                    verifyNoInteractions(processing);
                });
    }

    @Test void realTimerInvokesRecoveryAndStopsWithContext() {
        var jdbc = mock(JdbcTemplate.class);
        var processing = mock(FdsProcessingService.class);
        when(jdbc.queryForList(anyString(), eq(Long.class), anyLong(), anyString(), anyString(), anyInt()))
                .thenReturn(java.util.List.of(7L));
        runner.withBean(JdbcTemplate.class, () -> jdbc)
                .withBean(FdsProcessingService.class, () -> processing)
                .withPropertyValues("app.fds.aggregation.enabled=true", "app.fds.recovery.enabled=true",
                        "app.fds.recovery.scan-interval=100ms")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    verify(processing, timeout(3000).atLeast(2)).recover(7L);
                });
    }
}
