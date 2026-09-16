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
                        "KAFKA_EXTERNAL_PORT=29092"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();

                    Environment environment = context.getEnvironment();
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
                        "KAFKA_BOOTSTRAP_SERVERS=prod-kafka:9092"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();

                    Environment environment = context.getEnvironment();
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
}
