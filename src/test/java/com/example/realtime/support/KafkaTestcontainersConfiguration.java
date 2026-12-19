package com.example.realtime.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.kafka.ConfluentKafkaContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class KafkaTestcontainersConfiguration {

    /** The one Kafka image tag for tests, also used by tests that share a container across contexts. */
    public static final DockerImageName IMAGE = DockerImageName.parse("confluentinc/cp-kafka:7.6.1");

    @Bean
    @ServiceConnection
    ConfluentKafkaContainer kafkaContainer() {
        return new ConfluentKafkaContainer(IMAGE);
    }
}
