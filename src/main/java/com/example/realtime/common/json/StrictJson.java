package com.example.realtime.common.json;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

import java.math.BigDecimal;
import java.util.UUID;

/** Require the documented wire types before Bean Validation or command validation runs. */
public final class StrictJson {
    private StrictJson() { }

    public static final String UUID_PATTERN = "(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    public static final class RequestId extends ValueDeserializer<UUID> {
        @Override public UUID deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_STRING) || !parser.getString().matches(UUID_PATTERN)) {
                return context.reportInputMismatch(UUID.class, "Expected canonical UUID");
            }
            return UUID.fromString(parser.getString());
        }
    }

    public static final class Money extends ValueDeserializer<BigDecimal> {
        @Override public BigDecimal deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT) && !parser.hasToken(JsonToken.VALUE_NUMBER_FLOAT)) {
                return context.reportInputMismatch(BigDecimal.class, "Expected JSON number");
            }
            return parser.getDecimalValue();
        }
    }

    public static final class AccountNumber extends ValueDeserializer<String> {
        @Override public String deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(String.class, "Expected JSON string");
            }
            return parser.getString();
        }
    }
}
