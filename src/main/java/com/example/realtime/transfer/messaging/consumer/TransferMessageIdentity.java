package com.example.realtime.transfer.messaging.consumer;

public record TransferMessageIdentity(String group, String topic, int partition, long offset) {
    public TransferMessageIdentity {
        if (group == null || group.isBlank() || group.length() > 255
                || topic == null || topic.isBlank() || topic.length() > 255
                || partition < 0 || offset < 0) {
            throw new IllegalArgumentException("Invalid transfer message identity");
        }
    }
}
