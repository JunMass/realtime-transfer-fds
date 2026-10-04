package com.example.realtime.transfer.messaging.consumer;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "app.kafka.consumer.transfer-command",
        name = "enabled",
        havingValue = "true"
)
public class TransferCommandConsumer {

    public static final String LISTENER_ID = "transfer-command-settlement";
    static final String CONTAINER_FACTORY = "transferCommandKafkaListenerContainerFactory";

    private final TransferRecordProcessor processor;

    public TransferCommandConsumer(TransferRecordProcessor processor) {
        this.processor = processor;
    }

    @KafkaListener(
            id = LISTENER_ID,
            topics = "${app.kafka.topics.transfer-command}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = CONTAINER_FACTORY
    )
    public void consume(
            ConsumerRecord<byte[], byte[]> record,
            Acknowledgment acknowledgment
    ) {
        processor.process(record);
        acknowledgment.acknowledge();
    }
}
