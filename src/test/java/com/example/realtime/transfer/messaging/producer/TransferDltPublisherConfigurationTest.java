package com.example.realtime.transfer.messaging.producer;

import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class TransferDltPublisherConfigurationTest {

    @Test
    void keepsBootCommandTemplateAndUsesPrivateByteArrayProducerWithBoundedMetadataWait() {
        new ApplicationContextRunner()
                .withInitializer(context -> context.getBeanFactory()
                        .setConversionService(ApplicationConversionService.getSharedInstance()))
                .withConfiguration(AutoConfigurations.of(KafkaAutoConfiguration.class, JacksonAutoConfiguration.class))
                .withUserConfiguration(TransferDltPublisher.class)
                .withPropertyValues(
                        "spring.kafka.bootstrap-servers=localhost:19092",
                        "spring.kafka.producer.key-serializer=org.apache.kafka.common.serialization.StringSerializer",
                        "spring.kafka.producer.value-serializer=org.springframework.kafka.support.serializer.JacksonJsonSerializer",
                        "spring.kafka.producer.properties.max.block.ms=1000",
                        "app.kafka.topics.transfer-command-dlt=transfer-command-dlt",
                        "app.kafka.dlt.publish-timeout=10s")
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(KafkaTemplate.class);
                    KafkaTemplate<?, ?> commandTemplate = context.getBean(KafkaTemplate.class);
                    var commandProperties = commandTemplate.getProducerFactory().getConfigurationProperties();
                    assertThat(commandProperties.get(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG))
                            .isEqualTo(StringSerializer.class);
                    assertThat(commandProperties.get(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG))
                            .isEqualTo(JacksonJsonSerializer.class);

                    var dlt = context.getBean(TransferDltPublisher.class);
                    var dltTemplate = (KafkaTemplate<?, ?>) ReflectionTestUtils.getField(dlt, "template");
                    assertThat(dltTemplate).isNotNull().isNotSameAs(commandTemplate);
                    assertThat(dltTemplate.getProducerFactory()).isNotSameAs(commandTemplate.getProducerFactory());
                    var properties = dltTemplate.getProducerFactory().getConfigurationProperties();
                    assertThat(properties.get(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG))
                            .isEqualTo(commandProperties.get(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG));
                    assertThat(properties.get(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG)).isEqualTo(ByteArraySerializer.class);
                    assertThat(properties.get(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG)).isEqualTo(ByteArraySerializer.class);
                    assertThat(properties.get(ProducerConfig.ACKS_CONFIG)).isEqualTo("all");
                    assertThat(properties.get(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG)).isEqualTo(true);
                    assertThat(properties.get(ProducerConfig.MAX_BLOCK_MS_CONFIG)).isEqualTo(1000L);
                });
    }
}
