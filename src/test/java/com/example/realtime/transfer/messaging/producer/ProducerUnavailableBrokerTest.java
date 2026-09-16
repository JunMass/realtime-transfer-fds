package com.example.realtime.transfer.messaging.producer;

import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.exception.KafkaPublishException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProducerUnavailableBrokerTest {

    @Test
    void unavailableBrokerCannotBlockForTheKafkaDefaultSixtySeconds() throws Exception {
        // Reserve a loopback port without a Kafka server (no Docker needed).
        try (ServerSocket unavailable = new ServerSocket(0)) {
            new ApplicationContextRunner()
                    .withInitializer(new ConfigDataApplicationContextInitializer())
                    .withPropertyValues("spring.profiles.active=test",
                            "spring.kafka.bootstrap-servers=127.0.0.1:" + unavailable.getLocalPort())
                    .run(context -> {
                        KafkaProperties properties = Binder.get(context.getEnvironment())
                                .bind("spring.kafka", KafkaProperties.class).get();
                        var factory = new DefaultKafkaProducerFactory<String, TransferCommand>(
                                properties.buildProducerProperties());
                        factory.setPhysicalCloseTimeout(0);
                        try {
                            var producer = new TransferCommandProducer(new KafkaTemplate<>(factory),
                                    "transfer-command", Duration.ofSeconds(5));
                            var command = new TransferCommand(UUID.randomUUID(), 1L, 2L, BigDecimal.ONE);
                            long started = System.nanoTime();
                            assertThatThrownBy(() -> producer.publish(command))
                                    .isInstanceOf(KafkaPublishException.class);
                            assertThat(Duration.ofNanos(System.nanoTime() - started))
                                    .isLessThan(Duration.ofSeconds(6));
                        } finally {
                            factory.destroy();
                        }
                    });
        }
    }
}
