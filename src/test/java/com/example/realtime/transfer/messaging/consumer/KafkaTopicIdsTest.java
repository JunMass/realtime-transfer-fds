package com.example.realtime.transfer.messaging.consumer;

import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.Uuid;
import org.junit.jupiter.api.Test;
import org.springframework.boot.kafka.autoconfigure.ConcurrentKafkaListenerContainerFactoryConfigurer;
import org.springframework.kafka.core.ConsumerFactory;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class KafkaTopicIdsTest {
    private static final Uuid OLD = Uuid.fromString(TransferMessageStateStoreTest.TOPIC_ID);
    private static final Uuid RECREATED = Uuid.fromString("jZaovnNFmWr-jsXfRYg8Ig");

    private final Deque<Uuid> answers = new ArrayDeque<>();
    private final AtomicInteger lookups = new AtomicInteger();
    private final KafkaTopicIds topicIds = new KafkaTopicIds(topic -> {
        lookups.incrementAndGet();
        return answers.size() > 1 ? answers.poll() : answers.peek();
    });

    @Test void asksTheBrokerOnceAndKeepsItsAnswer() {
        answers.add(OLD);
        assertThat(topicIds.current("transfer-command")).isEqualTo(OLD.toString());
        assertThat(topicIds.current("transfer-command")).isEqualTo(OLD.toString());
        assertThat(lookups).hasValue(1);
    }

    @Test void refreshAsksAgainAndReplacesTheCachedId() {
        answers.addAll(List.of(OLD, RECREATED));
        topicIds.current("transfer-command");
        assertThat(topicIds.refresh("transfer-command")).isEqualTo(RECREATED.toString());
        assertThat(topicIds.current("transfer-command")).isEqualTo(RECREATED.toString());
        assertThat(lookups).hasValue(2);
    }

    @Test void assignmentDropsTheCacheOnlyForAssignedTopics() {
        answers.add(OLD);
        topicIds.current("transfer-command");
        topicIds.current("other-topic");
        topicIds.onPartitionsAssigned(List.of(new TopicPartition("transfer-command", 0)));
        topicIds.current("transfer-command");
        topicIds.current("other-topic");
        assertThat(lookups).hasValue(3);
    }

    @Test void revocationKeepsTheCache() {
        answers.add(OLD);
        topicIds.current("transfer-command");
        topicIds.onPartitionsRevoked(List.of(new TopicPartition("transfer-command", 0)));
        topicIds.current("transfer-command");
        assertThat(lookups).hasValue(1);
    }

    @Test void missingZeroOrMetadataIdIsNotAUsableTopicId() {
        for (Uuid unusable : new Uuid[] {null, Uuid.ZERO_UUID, Uuid.METADATA_TOPIC_ID}) {
            var ids = new KafkaTopicIds(topic -> unusable);
            assertThatThrownBy(() -> ids.current("transfer-command")).isInstanceOf(IllegalStateException.class)
                    .hasMessage("Kafka returned no usable topic ID");
        }
    }

    @Test void brokerFailureIsNotCachedAndPropagates() {
        var calls = new AtomicInteger();
        var ids = new KafkaTopicIds(topic -> {
            if (calls.incrementAndGet() == 1) throw new IllegalStateException("broker unavailable");
            return OLD;
        });
        assertThatThrownBy(() -> ids.current("transfer-command")).hasMessage("broker unavailable");
        assertThat(ids.current("transfer-command")).isEqualTo(OLD.toString());
    }

    @Test void kafkaFormOfTheIdIsWhatTheIdentityAccepts() {
        assertThat(TransferMessageIdentity.isTopicId(OLD.toString())).isTrue();
        assertThat(TransferMessageIdentity.isTopicId(Uuid.ZERO_UUID.toString())).isTrue();
        assertThat(Uuid.ZERO_UUID.toString()).isEqualTo(TransferMessageIdentity.PRE_V7_TOPIC_ID);
    }

    @Test void settlementContainerDropsTheCacheOnEveryAssignment() {
        @SuppressWarnings("unchecked")
        ConsumerFactory<Object, Object> consumerFactory = mock(ConsumerFactory.class);
        when(consumerFactory.getConfigurationProperties()).thenReturn(Map.of());
        var factory = new KafkaConsumerErrorConfiguration().transferCommandKafkaListenerContainerFactory(
                mock(ConcurrentKafkaListenerContainerFactoryConfigurer.class), consumerFactory, topicIds,
                TransferConsumerRestarts.off());
        assertThat(factory.getContainerProperties().getConsumerRebalanceListener()).isSameAs(topicIds);
    }
}
