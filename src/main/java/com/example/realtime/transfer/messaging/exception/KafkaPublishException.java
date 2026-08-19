package com.example.realtime.transfer.messaging.exception;

public class KafkaPublishException extends RuntimeException {

    public KafkaPublishException(Throwable cause) {
        super("Kafka 메시지 발행에 실패했습니다.", cause);
    }
}