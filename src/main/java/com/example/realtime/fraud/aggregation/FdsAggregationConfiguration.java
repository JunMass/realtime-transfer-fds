package com.example.realtime.fraud.aggregation;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import com.example.realtime.fraud.rule.FdsRuleProperties;
import com.example.realtime.fraud.rule.FdsRuleEvaluator;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({FdsAggregationProperties.class, FdsRuleProperties.class})
@ConditionalOnProperty(name = "app.fds.aggregation.enabled", havingValue = "true")
public class FdsAggregationConfiguration {
    @Bean
    FdsRuleEvaluator fdsRuleEvaluator(FdsRuleProperties properties) {
        return new FdsRuleEvaluator(properties);
    }

    @Bean
    RedisFdsWindowStore redisFdsWindowStore(StringRedisTemplate redis, FdsAggregationProperties policy) {
        return new RedisFdsWindowStore(redis, policy);
    }
}
