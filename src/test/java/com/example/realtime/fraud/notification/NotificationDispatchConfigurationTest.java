package com.example.realtime.fraud.notification;

import com.example.realtime.fraud.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import java.time.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationDispatchConfigurationTest {
    final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(NotificationConfiguration.class, NotificationDispatchConfiguration.class);
    @ParameterizedTest @CsvSource({"false,false", "true,false", "false,true"})
    void requiresBothFlags(boolean client, boolean dispatch) {
        context.withPropertyValues("app.notification.enabled=" + client, "app.notification.dispatch.enabled=" + dispatch)
                .run(c -> assertThat(c).hasNotFailed().doesNotHaveBean(NotificationScheduler.class)
                        .doesNotHaveBean(ScheduledAnnotationBeanPostProcessor.class));
    }
    @Test void registersFixedDelayOnFakeTimerWithoutSendingOrQuerying() {
        var timer = mock(TaskScheduler.class);
        when(timer.getClock()).thenReturn(Clock.systemUTC());
        var client = mock(SlackWebhookClient.class);
        var jdbc = mock(JdbcTemplate.class);
        context.withPropertyValues("app.notification.enabled=true", "app.notification.dispatch.enabled=true")
                .withBean(TaskScheduler.class, () -> timer).withBean(JdbcTemplate.class, () -> jdbc)
                .withBean(SlackWebhookClient.class, () -> client).withBean(SlackMessageFormatter.class, SlackMessageFormatter::new)
                .withBean(FraudAlertRepository.class, () -> mock(FraudAlertRepository.class))
                .withBean(NotificationDestinationRepository.class, () -> mock(NotificationDestinationRepository.class))
                .run(c -> {
                    assertThat(c).hasNotFailed().hasSingleBean(NotificationStateService.class)
                            .hasSingleBean(NotificationDispatchService.class).hasSingleBean(NotificationScheduler.class);
                    verify(timer).scheduleWithFixedDelay(any(Runnable.class), any(Instant.class), eq(Duration.ofSeconds(5)));
                    verifyNoInteractions(client);
                    verify(jdbc, never()).queryForList(anyString(), eq(Long.class), anyInt(), anyInt());
                });
    }
}
