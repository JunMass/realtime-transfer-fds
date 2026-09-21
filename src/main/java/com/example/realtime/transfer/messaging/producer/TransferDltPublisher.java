package com.example.realtime.transfer.messaging.producer;

import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.exception.DltPublishException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.LongSupplier;

@Component
public class TransferDltPublisher implements AutoCloseable {

    public static final String ORIGINAL_GROUP = "dlt-original-consumer-group";
    public static final String ORIGINAL_TOPIC = "dlt-original-topic";
    public static final String ORIGINAL_PARTITION = "dlt-original-partition";
    public static final String ORIGINAL_OFFSET = "dlt-original-offset";
    public static final String REQUEST_ID = "dlt-request-id";
    public static final String ERROR_CODE = "dlt-error-code";
    public static final String CREATED_AT = "dlt-created-at";

    private final KafkaTemplate<byte[], byte[]> template;
    private final ObjectMapper objectMapper;
    private final String topic;
    private final long timeoutNanos;
    private final long maxBlockNanos;
    private final Clock clock;
    private final LongSupplier nanoTime;
    private final Runnable closeFactory;

    @Autowired
    public TransferDltPublisher(
            ProducerFactory<Object, Object> sourceFactory,
            ObjectMapper objectMapper,
            @Value("${app.kafka.topics.transfer-command-dlt}") String topic,
            @Value("${app.kafka.dlt.publish-timeout}") Duration timeout
    ) {
        validateTimeout(timeout);
        var properties = new HashMap<>(sourceFactory.getConfigurationProperties());
        properties.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class);
        properties.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class);
        properties.put(ProducerConfig.ACKS_CONFIG, "all");
        properties.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
        properties.put(ProducerConfig.CLIENT_ID_CONFIG, "transfer-command-dlt-producer");
        properties.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, maxBlockMillis(timeout));
        // Reuse connection/security properties, but do not create a KafkaTemplate bean that
        // would make Boot back off from the existing command Producer configuration.
        var factory = new DefaultKafkaProducerFactory<byte[], byte[]>(properties);
        this.template = new KafkaTemplate<>(factory);
        this.objectMapper = objectMapper;
        this.topic = validateTopic(topic);
        this.timeoutNanos = timeout.toNanos();
        this.maxBlockNanos = TimeUnit.MILLISECONDS.toNanos(maxBlockMillis(timeout));
        this.clock = Clock.systemUTC();
        this.nanoTime = System::nanoTime;
        this.closeFactory = factory::destroy;
    }

    TransferDltPublisher(KafkaTemplate<byte[], byte[]> template, ObjectMapper objectMapper,
                         String topic, Duration timeout, Clock clock, LongSupplier nanoTime) {
        validateTimeout(timeout);
        this.template = template;
        this.objectMapper = objectMapper;
        this.topic = validateTopic(topic);
        this.timeoutNanos = timeout.toNanos();
        this.maxBlockNanos = TimeUnit.MILLISECONDS.toNanos(maxBlockMillis(timeout));
        this.clock = clock;
        this.nanoTime = nanoTime;
        this.closeFactory = () -> { };
    }

    public RecordMetadata publishCommand(ConsumerRecord<String, TransferCommand> original,
                                         String consumerGroup, TransferDltErrorCode errorCode) {
        Objects.requireNonNull(original, "original must not be null");
        TransferCommand command = Objects.requireNonNull(original.value(), "command must not be null");
        long started = nanoTime.getAsLong();
        try {
            return send(original, consumerGroup, errorCode, command.requestId(),
                    original.key() == null ? null : utf8(original.key()),
                    objectMapper.writeValueAsBytes(command), started);
        } catch (JsonProcessingException exception) {
            throw new DltPublishException(exception);
        }
    }

    /** Raw bytes must be extracted by the recovery boundary; no untrusted headers are decoded here. */
    public RecordMetadata publishRaw(ConsumerRecord<byte[], byte[]> original, String consumerGroup,
                                     TransferDltErrorCode errorCode, UUID knownRequestId) {
        Objects.requireNonNull(original, "original must not be null");
        long started = nanoTime.getAsLong();
        return send(original, consumerGroup, errorCode, knownRequestId,
                original.key() == null ? null : original.key().clone(),
                original.value() == null ? null : original.value().clone(), started);
    }

    private RecordMetadata send(ConsumerRecord<?, ?> original, String group, TransferDltErrorCode code,
                                UUID requestId, byte[] key, byte[] value, long started) {
        if (group == null || group.isBlank() || group.length() > 255
                || original.topic() == null || original.topic().isBlank()
                || original.partition() < 0 || original.offset() < 0) {
            throw new IllegalArgumentException("Valid original message identity is required");
        }
        Objects.requireNonNull(code, "errorCode must not be null");
        var headers = new RecordHeaders();
        headers.add(ORIGINAL_GROUP, utf8(group));
        headers.add(ORIGINAL_TOPIC, utf8(original.topic()));
        headers.add(ORIGINAL_PARTITION, ByteBuffer.allocate(4).putInt(original.partition()).array());
        headers.add(ORIGINAL_OFFSET, ByteBuffer.allocate(8).putLong(original.offset()).array());
        headers.add(ERROR_CODE, utf8(code.name()));
        headers.add(CREATED_AT, utf8(clock.instant().toString()));
        if (requestId != null) {
            headers.add(REQUEST_ID, utf8(requestId.toString()));
        }
        var record = new ProducerRecord<>(topic, original.partition(), null, key, value, headers);
        try {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("DLT publication interrupted before send");
            }
            // Reserve the configured metadata/buffer wait before starting another blocking call.
            if (remaining(started) < maxBlockNanos) {
                throw new TimeoutException("Insufficient DLT send budget");
            }
            var future = template.send(record);
            long remaining = remaining(started);
            if (remaining <= 0) {
                throw new TimeoutException("DLT send budget exhausted");
            }
            return future.get(remaining, TimeUnit.NANOSECONDS).getRecordMetadata();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new DltPublishException(exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new DltPublishException(exception);
        } catch (RuntimeException exception) {
            throw new DltPublishException(exception);
        }
    }

    private long remaining(long started) {
        return timeoutNanos - (nanoTime.getAsLong() - started);
    }

    private static long maxBlockMillis(Duration timeout) {
        return Math.min(1000L, Math.max(1L, timeout.toMillis() / 2));
    }

    private static void validateTimeout(Duration timeout) {
        if (timeout == null || timeout.compareTo(Duration.ofMillis(2)) < 0
                || timeout.compareTo(Duration.ofSeconds(10)) > 0) {
            throw new IllegalArgumentException("DLT publish timeout must be between 2ms and 10s");
        }
    }

    private static String validateTopic(String topic) {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("DLT topic must not be blank");
        }
        return topic;
    }

    private static byte[] utf8(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public void close() {
        try {
            template.destroy();
        } finally {
            closeFactory.run();
        }
    }
}
