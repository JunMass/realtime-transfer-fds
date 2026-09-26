package com.example.realtime.fraud.aggregation;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.core.StringRedisTemplate;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class FdsAggregationConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(FdsAggregationConfiguration.class);

    @Test void disabledByDefault() {
        runner.run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(RedisFdsWindowStore.class));
    }

    @Test void bindsDefaultsAndCreatesStoreWithoutConnecting() {
        var redis = mock(StringRedisTemplate.class);
        runner.withBean(StringRedisTemplate.class, () -> redis)
                .withPropertyValues("app.fds.aggregation.enabled=true")
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(RedisFdsWindowStore.class);
                    assertThat(context).hasSingleBean(com.example.realtime.fraud.rule.FdsRuleEvaluator.class);
                    assertThat(context.getBean(com.example.realtime.fraud.rule.FdsRuleProperties.class).frequencyThreshold()).isEqualTo(5);
                    assertThat(context.getBean(FdsAggregationProperties.class)).isEqualTo(FdsWindowCalculatorTest.policy());
                    // Spring invokes the mock bean's lifecycle method; that is not a Redis connection.
                    verify(redis, never()).getConnectionFactory();
                });
    }

    @Test void rejectsUnsafeRetentionConfiguration() {
        runner.withBean(StringRedisTemplate.class, () -> mock(StringRedisTemplate.class))
                .withPropertyValues("app.fds.aggregation.enabled=true", "app.fds.aggregation.retention=1m")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test void bindsRuleOverridesAndRejectsInvalidThreshold() {
        runner.withBean(StringRedisTemplate.class, () -> mock(StringRedisTemplate.class))
                .withPropertyValues("app.fds.aggregation.enabled=true", "app.fds.rules.frequency-threshold=8",
                        "app.fds.rules.amount-threshold=7000000", "app.fds.rules.recipient-threshold=6")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(com.example.realtime.fraud.rule.FdsRuleProperties.class))
                            .isEqualTo(new com.example.realtime.fraud.rule.FdsRuleProperties(8, new java.math.BigDecimal("7000000"), 6));
                });
        runner.withBean(StringRedisTemplate.class, () -> mock(StringRedisTemplate.class))
                .withPropertyValues("app.fds.aggregation.enabled=true", "app.fds.rules.frequency-threshold=0")
                .run(context -> assertThat(context).hasFailed());
    }
}
