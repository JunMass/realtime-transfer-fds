package com.example.realtime.transfer.messaging.consumer;

/**
 * One Kafka message as the settlement consumer saw it.
 * The topic ID tells a recreated topic apart from the old one with the same name and offsets.
 */
public record TransferMessageIdentity(String group, String topic, String topicId, int partition, long offset) {
    /** Kafka's reserved zero topic ID; V7 gives it to rows written before topic IDs were recorded. */
    public static final String PRE_V7_TOPIC_ID = "AAAAAAAAAAAAAAAAAAAAAA";

    public TransferMessageIdentity {
        if (group == null || group.isBlank() || group.length() > 255
                || topic == null || topic.isBlank() || topic.length() > 255
                || !isTopicId(topicId) || PRE_V7_TOPIC_ID.equals(topicId)
                || partition < 0 || offset < 0) {
            throw new IllegalArgumentException("Invalid transfer message identity");
        }
    }

    /** Kafka prints a topic ID as 22 URL-safe base64 characters without padding. */
    public static boolean isTopicId(String value) {
        return value != null && value.matches("[A-Za-z0-9_-]{22}");
    }
}
