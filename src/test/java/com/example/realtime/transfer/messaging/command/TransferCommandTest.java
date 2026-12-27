package com.example.realtime.transfer.messaging.command;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;
import org.springframework.kafka.support.KafkaUtils;
import org.apache.kafka.common.header.internals.RecordHeaders;
import java.nio.charset.StandardCharsets;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransferCommandTest {

    private static final UUID REQUEST_ID =
            UUID.fromString("6a8f4bd1-4c37-4b45-87fd-0de43e0bc190");

    private final JsonMapper objectMapper = JsonMapper.builder().build();

    @Test
    void rejectsStringMoneyAndAbbreviatedUuidOnTheWire() {
        String json = objectMapper.writeValueAsString(command(1L, 2L, new BigDecimal("123.45")));
        for (String invalid : new String[] {json.replace("123.45", "\"123.45\""),
                json.replace(REQUEST_ID.toString(), "1-2-3-4-5")}) {
            assertThatThrownBy(() -> objectMapper.readValue(invalid, TransferCommand.class))
                    .isInstanceOf(tools.jackson.core.JacksonException.class);
        }
    }

    @Test
    void createsValidCommand() {
        TransferCommand command = command(1L, 2L, new BigDecimal("50000.00"));

        assertThat(command.requestId()).isEqualTo(REQUEST_ID);
        assertThat(command.sourceAccountId()).isEqualTo(1L);
        assertThat(command.targetAccountId()).isEqualTo(2L);
        assertThat(command.amount()).isEqualByComparingTo("50000.00");
    }

    @Test
    void serializesToStableJsonPayload() throws Exception {
        TransferCommand command = command(1L, 2L, new BigDecimal("50000.00"));

        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsBytes(command));

        assertThat(json.size()).isEqualTo(4);
        assertThat(json.get("requestId").stringValue()).isEqualTo(REQUEST_ID.toString());
        assertThat(json.get("sourceAccountId").longValue()).isEqualTo(1L);
        assertThat(json.get("targetAccountId").longValue()).isEqualTo(2L);
        assertThat(json.get("amount").decimalValue()).isEqualByComparingTo("50000.00");
    }

    @Test
    void realKafkaSerializerPreservesLargeIdsAndExactMoneyWithoutTypeHeaders() {
        var expected = command(9007199254740993L, Long.MAX_VALUE,
                new BigDecimal("99999999999999999.99"));
        var headers = new RecordHeaders();
        try (var serializer = new JacksonJsonSerializer<TransferCommand>();
             var deserializer = new JacksonJsonDeserializer<>(TransferCommand.class, false)) {
            serializer.configure(Map.of(JacksonJsonSerializer.ADD_TYPE_INFO_HEADERS, false), false);

            byte[] bytes = serializer.serialize("transfer-command", headers, expected);
            // The deserializer removes type headers, so inspect the producer output first.
            assertThat(headers.toArray()).isEmpty();
            var restored = deserializer.deserialize("transfer-command", headers, bytes);

            assertThat(objectMapper.readTree(bytes).size()).isEqualTo(4);
            assertThat(restored).isEqualTo(expected);
            assertThat(restored.amount()).isEqualByComparingTo("99999999999999999.99");
        }
    }

    @Test
    void rejectsNullRequestId() {
        assertThatThrownBy(() -> new TransferCommand(
                null,
                1L,
                2L,
                new BigDecimal("50000.00")
        ))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("requestId must not be null");
    }

    @Test
    void rejectsNullSourceAccountId() {
        assertThatThrownBy(() -> new TransferCommand(
                REQUEST_ID,
                null,
                2L,
                new BigDecimal("50000.00")
        ))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("sourceAccountId must not be null");
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L})
    void rejectsNonPositiveSourceAccountId(long sourceAccountId) {
        assertThatThrownBy(() -> command(
                sourceAccountId,
                2L,
                new BigDecimal("50000.00")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("sourceAccountId must be positive");
    }

    @Test
    void rejectsNullTargetAccountId() {
        assertThatThrownBy(() -> new TransferCommand(
                REQUEST_ID,
                1L,
                null,
                new BigDecimal("50000.00")
        ))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("targetAccountId must not be null");
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L})
    void rejectsNonPositiveTargetAccountId(long targetAccountId) {
        assertThatThrownBy(() -> command(
                1L,
                targetAccountId,
                new BigDecimal("50000.00")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("targetAccountId must be positive");
    }

    @Test
    void rejectsSameSourceAndTargetAccount() {
        assertThatThrownBy(() -> command(
                1L,
                1L,
                new BigDecimal("50000.00")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("sourceAccountId and targetAccountId must be different");
    }

    @Test
    void rejectsNullAmount() {
        assertThatThrownBy(() -> command(1L, 2L, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("amount must not be null");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.00", "-0.01"})
    void rejectsNonPositiveAmount(String amount) {
        assertThatThrownBy(() -> command(1L, 2L, new BigDecimal(amount)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("amount must be positive");
    }

    @Test
    void rejectsAmountWithMoreThanTwoEffectiveFractionDigits() {
        assertThatThrownBy(() -> command(1L, 2L, new BigDecimal("100.001")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("amount must not exceed 2 fraction digits");
    }

    @Test
    void rejectsAmountWithMoreThanSeventeenIntegerDigits() {
        assertThatThrownBy(() -> command(
                1L,
                2L,
                new BigDecimal("100000000000000000.00")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("amount must not exceed 17 integer digits");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2.9", "2.0", "2e0", "\"2\"", "9223372036854775808"})
    void kafkaDeserializerRejectsNonIntegerIds(String id) {
        try (var deserializer = new ErrorHandlingDeserializer<>(new JacksonJsonDeserializer<>(TransferCommand.class, false))) {
            for (String field : new String[]{"sourceAccountId", "targetAccountId"}) {
                String json = "{\"requestId\":\"" + REQUEST_ID
                        + "\",\"sourceAccountId\":1,\"targetAccountId\":9,\"amount\":100}";
                json = json.replaceAll("\"" + field + "\":[19]", "\"" + field + "\":" + id);
                var headers = new RecordHeaders();
                assertThat(deserializer.deserialize("transfer-command", headers, json.getBytes(StandardCharsets.UTF_8)))
                        .isNull();
                assertThat(headers.lastHeader(KafkaUtils.VALUE_DESERIALIZER_EXCEPTION_HEADER)).isNotNull();
            }
        }
    }

    @Test
    void kafkaDeserializerAcceptsIntegerIds() throws Exception {
        TransferCommand expected = command(1L, 2L, new BigDecimal("100.00"));
        try (var deserializer = new JacksonJsonDeserializer<>(TransferCommand.class, false)) {
            assertThat(deserializer.deserialize("transfer-command", objectMapper.writeValueAsBytes(expected)))
                    .isEqualTo(expected);
        }
    }

    private TransferCommand command(
            Long sourceAccountId,
            Long targetAccountId,
            BigDecimal amount
    ) {
        return new TransferCommand(REQUEST_ID, sourceAccountId, targetAccountId, amount);
    }
}
