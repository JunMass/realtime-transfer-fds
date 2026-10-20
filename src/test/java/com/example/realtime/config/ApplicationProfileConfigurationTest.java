package com.example.realtime.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.Environment;

import static org.assertj.core.api.Assertions.assertThat;

class ApplicationProfileConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer());

    @Test
    void localProfileUsesTheSameVariablesAsDockerCompose() {
        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=local",
                        "POSTGRES_DB=configuration_test",
                        "POSTGRES_USER=configuration_user",
                        "POSTGRES_PASSWORD=configuration_password",
                        "POSTGRES_PORT=25432",
                        "KAFKA_EXTERNAL_PORT=29092",
                        "REDIS_PORT=26379"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();

                    Environment environment = context.getEnvironment();
                    assertThat(environment.getProperty("server.address")).isEqualTo("127.0.0.1");
                    assertThat(environment.getProperty("spring.data.redis.host")).isEqualTo("localhost");
                    assertThat(environment.getProperty("spring.data.redis.port")).isEqualTo("26379");
                    assertRedisDefaults(environment);
                    assertThat(environment.getProperty("spring.config.import"))
                            .isEqualTo("optional:file:.env[.sharedenv]");
                    assertThat(environment.getProperty("spring.datasource.url"))
                            .isEqualTo("jdbc:postgresql://localhost:25432/configuration_test");
                    assertThat(environment.getProperty("spring.datasource.username"))
                            .isEqualTo("configuration_user");
                    assertThat(environment.getProperty("spring.datasource.password"))
                            .isEqualTo("configuration_password");
                    assertThat(environment.getProperty("spring.kafka.bootstrap-servers"))
                            .isEqualTo("localhost:29092");
                    assertThat(environment.getProperty("spring.kafka.producer.properties.max.block.ms"))
                            .isEqualTo("1000");
                    assertThat(environment.getProperty(
                            "app.kafka.consumer.transfer-command.enabled",
                            Boolean.class
                    )).isFalse();
                });
    }

    @Test
    void prodProfileUsesExplicitDatabaseAndKafkaEnvironmentVariables() {
        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "DB_URL=jdbc:postgresql://prod-db:5432/realtime_transfer",
                        "DB_USERNAME=prod_user",
                        "DB_PASSWORD=prod_password",
                        "KAFKA_BOOTSTRAP_SERVERS=prod-kafka:9092",
                        "REDIS_URL=redis://prod-redis:6379"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();

                    Environment environment = context.getEnvironment();
                    assertThat(environment.getProperty("spring.data.redis.url")).isEqualTo("redis://prod-redis:6379");
                    assertRedisDefaults(environment);
                    assertThat(environment.getProperty("spring.datasource.url"))
                            .isEqualTo("jdbc:postgresql://prod-db:5432/realtime_transfer");
                    assertThat(environment.getProperty("spring.datasource.username"))
                            .isEqualTo("prod_user");
                    assertThat(environment.getProperty("spring.datasource.password"))
                            .isEqualTo("prod_password");
                    assertThat(environment.getProperty("spring.kafka.bootstrap-servers"))
                            .isEqualTo("prod-kafka:9092");
                    assertThat(environment.getProperty(
                            "app.kafka.consumer.transfer-command.enabled",
                            Boolean.class
                    )).isFalse();
                });
    }
    @Test
    void testProfileExcludesRedisAutoConfiguration() {
        contextRunner
                .withPropertyValues("spring.profiles.active=test")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    var exclusions = org.springframework.boot.context.properties.bind.Binder
                            .get(context.getEnvironment())
                            .bind("spring.autoconfigure.exclude",
                                    org.springframework.boot.context.properties.bind.Bindable.listOf(String.class))
                            .orElseThrow(IllegalStateException::new);
                    assertThat(exclusions).containsExactly(
                            "org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration",
                            "org.springframework.boot.data.redis.autoconfigure.DataRedisReactiveAutoConfiguration");
                    assertRedisDefaults(context.getEnvironment());
                });
    }

    private static void assertRedisDefaults(Environment environment) {
        assertThat(environment.getProperty("management.endpoints.web.exposure.include")).isEqualTo("health,info,metrics");
        assertThat(environment.getProperty("management.endpoint.health.group.readiness.include"))
                .isEqualTo("readinessState,db,transferConsumer");
        assertThat(environment.getProperty("management.endpoint.health.group.liveness.include"))
                .isEqualTo("livenessState");
        assertThat(environment.getProperty("management.endpoint.health.show-details")).isEqualTo("never");
        assertThat(environment.getProperty("management.endpoint.health.show-components")).isEqualTo("never");
        assertThat(environment.getProperty("spring.data.redis.connect-timeout")).isEqualTo("2s");
        assertThat(environment.getProperty("spring.data.redis.timeout")).isEqualTo("2s");
        assertThat(environment.getProperty("spring.data.redis.repositories.enabled", Boolean.class)).isFalse();
    }
}
