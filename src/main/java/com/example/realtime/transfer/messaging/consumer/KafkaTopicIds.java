package com.example.realtime.transfer.messaging.consumer;

import org.apache.kafka.clients.consumer.ConsumerRebalanceListener;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.Uuid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Kafka topic IDs for the message identity.
 * A ConsumerRecord carries no topic ID, so the broker is asked through the Admin API and the answer is cached.
 * The cache is dropped whenever partitions are assigned, so a restart or rebalance asks again.
 */
@Component
public class KafkaTopicIds implements ConsumerRebalanceListener {

    @FunctionalInterface
    interface Lookup {
        Uuid topicId(String topic);
    }

    private final Lookup lookup;
    private final Map<String, String> cache = new ConcurrentHashMap<>();

    @Autowired
    public KafkaTopicIds(KafkaAdmin admin) {
        this(topic -> {
            var description = admin.describeTopics(topic).get(topic);
            return description == null ? null : description.topicId();
        });
    }

    KafkaTopicIds(Lookup lookup) {
        this.lookup = lookup;
    }

    /** The cached ID, or the broker's answer on first use. */
    public String current(String topic) {
        var cached = cache.get(topic);
        if (cached != null) return cached;
        // Ask outside the map so a slow broker call does not block other topics.
        var id = describe(topic);
        var raced = cache.putIfAbsent(topic, id);
        return raced == null ? id : raced;
    }

    /** Asks the broker again and replaces the cached ID. */
    public String refresh(String topic) {
        var id = describe(topic);
        cache.put(topic, id);
        return id;
    }

    @Override
    public void onPartitionsAssigned(Collection<TopicPartition> partitions) {
        partitions.forEach(partition -> cache.remove(partition.topic()));
    }

    @Override
    public void onPartitionsRevoked(Collection<TopicPartition> partitions) {
        // Assignment drops the cache; nothing to keep in step on revocation.
    }

    private String describe(String topic) {
        var id = lookup.topicId(topic);
        // The zero ID marks rows from before V7, and the metadata ID belongs to KRaft's own log.
        if (id == null || Uuid.ZERO_UUID.equals(id) || Uuid.METADATA_TOPIC_ID.equals(id)) {
            throw new IllegalStateException("Kafka returned no usable topic ID");
        }
        return id.toString();
    }
}
