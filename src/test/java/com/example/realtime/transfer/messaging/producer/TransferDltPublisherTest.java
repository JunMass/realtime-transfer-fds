package com.example.realtime.transfer.messaging.producer;

import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.exception.DltPublishException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.json.JsonMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferDltPublisherTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-09-21T00:00:00Z"), ZoneOffset.UTC);
    @Mock private KafkaTemplate<byte[], byte[]> template;
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final AtomicLong time = new AtomicLong();
    private TransferDltPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new TransferDltPublisher(template, mapper, "transfer-command-dlt",
                Duration.ofSeconds(10), CLOCK, time::get);
    }

    @AfterEach
    void clearInterrupt() {
        Thread.interrupted();
    }

    @Test
    void publishesFourFieldJsonOnOriginalPartitionWithAllowlistedHeaders() throws Exception {
        var original = commandRecord();
        original.headers().add("Authorization", "secret".getBytes(StandardCharsets.UTF_8));
        original.headers().add(TransferDltPublisher.ORIGINAL_OFFSET, new byte[]{99});
        original.headers().add("__TypeId__", new byte[]{1});
        RecordMetadata metadata = succeed();

        assertThat(publisher.publishCommand(original, "settlement", TransferDltErrorCode.INSUFFICIENT_BALANCE))
                .isSameAs(metadata);

        var sent = sentRecord();
        assertThat(sent.topic()).isEqualTo("transfer-command-dlt");
        assertThat(sent.partition()).isEqualTo(2);
        assertThat(sent.key()).isEqualTo("1".getBytes(StandardCharsets.UTF_8));
        var json = mapper.readTree(sent.value());
        assertThat(json.size()).isEqualTo(4);
        assertThat(json.get("requestId").asString()).isEqualTo(original.value().requestId().toString());
        assertThat(json.get("sourceAccountId").asLong()).isEqualTo(1L);
        assertThat(json.get("targetAccountId").asLong()).isEqualTo(2L);
        assertThat(json.get("amount").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(sent.headers().toArray()).hasSize(7);
        assertThat(header(sent, TransferDltPublisher.ORIGINAL_GROUP)).isEqualTo("settlement");
        assertThat(header(sent, TransferDltPublisher.ORIGINAL_TOPIC)).isEqualTo("transfer-command");
        assertThat(ByteBuffer.wrap(sent.headers().lastHeader(TransferDltPublisher.ORIGINAL_PARTITION).value()).getInt())
                .isEqualTo(2);
        assertThat(ByteBuffer.wrap(sent.headers().lastHeader(TransferDltPublisher.ORIGINAL_OFFSET).value()).getLong())
                .isEqualTo(42L);
        assertThat(header(sent, TransferDltPublisher.ERROR_CODE)).isEqualTo("INSUFFICIENT_BALANCE");
        assertThat(header(sent, TransferDltPublisher.REQUEST_ID)).isEqualTo(original.value().requestId().toString());
        assertThat(header(sent, TransferDltPublisher.CREATED_AT)).isEqualTo(CLOCK.instant().toString());
        assertThat(sent.headers().lastHeader("Authorization")).isNull();
        assertThat(sent.headers().lastHeader("__TypeId__")).isNull();
    }

    @Test
    void preservesMalformedBytesWithoutJsonOrBase64ConversionAndCopiesArrays() {
        byte[] key = {(byte) 0xff, 0, 1};
        byte[] value = {(byte) 0xfe, '{', 0};
        var original = new ConsumerRecord<>("transfer-command", 1, 5L, key, value);
        original.headers().add("exception", new byte[]{99});
        succeed();
        publisher.publishRaw(original, "settlement", TransferDltErrorCode.INVALID_MESSAGE, null);
        key[0] = 0;
        value[0] = 0;
        var sent = sentRecord();
        assertThat(sent.key()).containsExactly((byte) 0xff, (byte) 0, (byte) 1);
        assertThat(sent.value()).containsExactly((byte) 0xfe, (byte) '{', (byte) 0);
        assertThat(sent.headers().toArray()).hasSize(6);
        assertThat(sent.headers().lastHeader("exception")).isNull();
        assertThat(sent.headers().lastHeader(TransferDltPublisher.REQUEST_ID)).isNull();
    }

    @Test
    void preservesNullRawKeyAndValueAndKnownRequestId() {
        UUID requestId = UUID.randomUUID();
        succeed();
        publisher.publishRaw(new ConsumerRecord<>("transfer-command", 0, 0L, null, null),
                "settlement", TransferDltErrorCode.INVALID_MESSAGE, requestId);
        assertThat(sentRecord().key()).isNull();
        assertThat(sentRecord().value()).isNull();
        assertThat(header(sentRecord(), TransferDltPublisher.REQUEST_ID)).isEqualTo(requestId.toString());
    }

    @Test
    void wrapsImmediateSendFailure() {
        when(template.send(anyRecord())).thenThrow(new KafkaException("send failed"));
        assertThatThrownBy(this::publish).isInstanceOf(DltPublishException.class)
                .hasCauseInstanceOf(KafkaException.class);
    }

    @Test
    void wrapsAsynchronousFailure() {
        when(template.send(anyRecord())).thenReturn(CompletableFuture.failedFuture(new IllegalStateException("failure")));
        assertThatThrownBy(this::publish).isInstanceOf(DltPublishException.class)
                .hasCauseInstanceOf(ExecutionException.class);
    }

    @Test
    void lateCompletionAfterTimeoutIsNotReportedAsConfirmedPublication() {
        var delayed = new CompletableFuture<SendResult<byte[], byte[]>>();
        when(template.send(anyRecord())).thenReturn(delayed);
        publisher = new TransferDltPublisher(template, mapper, "transfer-command-dlt",
                Duration.ofMillis(10), CLOCK, time::get);
        assertThatThrownBy(this::publish).isInstanceOf(DltPublishException.class)
                .hasCauseInstanceOf(TimeoutException.class);
        assertThat(delayed.isDone()).isFalse();
        // Timeout cannot revoke a broker write. A late completion remains possible.
        assertThat(delayed.complete(new SendResult<>(sentRecord(), mock(RecordMetadata.class)))).isTrue();
        assertThat(delayed.isCompletedExceptionally()).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void subtractsSendTimeFromFutureWaitBudget() throws Exception {
        CompletableFuture<SendResult<byte[], byte[]>> future = mock(CompletableFuture.class);
        when(template.send(anyRecord())).thenAnswer(invocation -> {
            time.set(TimeUnit.SECONDS.toNanos(4));
            return future;
        });
        when(future.get(anyLong(), eq(TimeUnit.NANOSECONDS))).thenThrow(new TimeoutException("ACK timeout"));
        assertThatThrownBy(this::publish).isInstanceOf(DltPublishException.class)
                .hasCauseInstanceOf(TimeoutException.class);
        verify(future).get(TimeUnit.SECONDS.toNanos(6), TimeUnit.NANOSECONDS);
    }

    @Test
    void doesNotReportSuccessWhenSendExhaustsBudget() {
        when(template.send(anyRecord())).thenAnswer(invocation -> {
            time.set(TimeUnit.SECONDS.toNanos(11));
            return CompletableFuture.completedFuture(mock(SendResult.class));
        });
        assertThatThrownBy(this::publish).isInstanceOf(DltPublishException.class)
                .hasCauseInstanceOf(TimeoutException.class);
    }

    @Test
    void refusesSendWhenSerializationLeavesInsufficientMetadataBudget() throws Exception {
        JsonMapper slowMapper = mock(JsonMapper.class);
        when(slowMapper.writeValueAsBytes(any())).thenAnswer(invocation -> {
            time.set(TimeUnit.MILLISECONDS.toNanos(9500));
            return new byte[]{1};
        });
        publisher = new TransferDltPublisher(template, slowMapper, "transfer-command-dlt",
                Duration.ofSeconds(10), CLOCK, time::get);
        assertThatThrownBy(this::publish).isInstanceOf(DltPublishException.class)
                .hasCauseInstanceOf(TimeoutException.class);
        verifyNoInteractions(template);
    }

    @Test
    void serializationFailureDoesNotSend() throws Exception {
        JsonMapper failingMapper = mock(JsonMapper.class);
        when(failingMapper.writeValueAsBytes(any())).thenThrow(DatabindException.from((JsonParser) null, "failure"));
        publisher = new TransferDltPublisher(template, failingMapper, "transfer-command-dlt",
                Duration.ofSeconds(10), CLOCK, time::get);
        assertThatThrownBy(this::publish).isInstanceOf(DltPublishException.class)
                .hasCauseInstanceOf(JacksonException.class);
        verifyNoInteractions(template);
    }

    @Test
    void alreadyInterruptedThreadDoesNotSend() {
        Thread.currentThread().interrupt();
        assertThatThrownBy(this::publish).isInstanceOf(DltPublishException.class)
                .hasCauseInstanceOf(InterruptedException.class);
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
        verifyNoInteractions(template);
    }

    @Test
    @SuppressWarnings("unchecked")
    void restoresInterruptWhenFutureWaitIsInterrupted() throws Exception {
        CompletableFuture<SendResult<byte[], byte[]>> future = mock(CompletableFuture.class);
        when(template.send(anyRecord())).thenReturn(future);
        when(future.get(anyLong(), eq(TimeUnit.NANOSECONDS))).thenThrow(new InterruptedException());
        assertThatThrownBy(this::publish).isInstanceOf(DltPublishException.class)
                .hasCauseInstanceOf(InterruptedException.class);
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void requiresOriginalConsumerGroup(String group) {
        assertThatThrownBy(() -> publisher.publishCommand(commandRecord(), group, TransferDltErrorCode.INVALID_MESSAGE))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(template);
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0, 1, 10001})
    void rejectsInvalidTimeout(long millis) {
        assertThatThrownBy(() -> new TransferDltPublisher(template, mapper, "dlt",
                Duration.ofMillis(millis), CLOCK, time::get)).isInstanceOf(IllegalArgumentException.class);
    }

    private void publish() {
        publisher.publishCommand(commandRecord(), "settlement", TransferDltErrorCode.INSUFFICIENT_BALANCE);
    }

    private ConsumerRecord<String, TransferCommand> commandRecord() {
        return new ConsumerRecord<>("transfer-command", 2, 42L, "1",
                new TransferCommand(UUID.randomUUID(), 1L, 2L, new BigDecimal("100.00")));
    }

    private RecordMetadata succeed() {
        RecordMetadata metadata = mock(RecordMetadata.class);
        when(template.send(anyRecord())).thenAnswer(invocation ->
                CompletableFuture.completedFuture(new SendResult<>(invocation.getArgument(0), metadata)));
        return metadata;
    }

    @SuppressWarnings("unchecked")
    private ProducerRecord<byte[], byte[]> sentRecord() {
        ArgumentCaptor<ProducerRecord<byte[], byte[]>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(template).send(captor.capture());
        return captor.getValue();
    }

    private static ProducerRecord<byte[], byte[]> anyRecord() {
        return any();
    }

    private String header(ProducerRecord<byte[], byte[]> record, String name) {
        return new String(record.headers().lastHeader(name).value(), StandardCharsets.UTF_8);
    }
}
