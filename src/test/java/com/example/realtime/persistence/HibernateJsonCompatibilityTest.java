package com.example.realtime.persistence;

import org.hibernate.type.descriptor.WrapperOptions;
import org.hibernate.type.descriptor.java.JavaType;
import org.hibernate.type.format.jackson.JacksonJsonFormatMapper;
import org.hibernate.type.spi.TypeConfiguration;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/** Checks Hibernate's own JSON mapper, not PostgreSQL/JPA storage or a Boot JSON bean. */
class HibernateJsonCompatibilityTest {
    private Map<String, Object> evidenceType;
    private Map<String, Instant> temporalType;

    @Test
    void officialHibernateMapperRoundTripsRepresentativeEvidenceWithItsJackson2RuntimeBridge() throws Exception {
        var mapper = new JacksonJsonFormatMapper();
        var options = mock(WrapperOptions.class);
        JavaType<Map<String, Object>> type = javaType("evidenceType");
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("schemaVersion", 1);
        evidence.put("transferId", 9007199254740993L);
        evidence.put("ruleCode", "HIGH_FREQUENCY");
        evidence.put("observedValue", "50000.00");
        evidence.put("riskScore", 40);
        evidence.put("historyStartedAt", "2026-10-19T00:00:00Z");
        evidence.put("nextRetryAt", null);

        String json = mapper.toString(evidence, type, options);
        Map<String, Object> restored = mapper.fromString(json, type, options);

        assertThat(restored).isEqualTo(evidence);
        var applicationJson = JsonMapper.builder().build().readTree(json);
        assertThat(applicationJson.get("transferId").longValue()).isEqualTo(9007199254740993L);
        assertThat(applicationJson.get("observedValue").stringValue()).isEqualTo("50000.00");
        assertThat(applicationJson.get("nextRetryAt").isNull()).isTrue();
        verifyNoInteractions(options);
    }

    @Test
    void hibernateBridgeStillDiscoversJavaTimeWithoutRegisteringABootJackson2Bean() throws Exception {
        var mapper = new JacksonJsonFormatMapper();
        var options = mock(WrapperOptions.class);
        JavaType<Map<String, Instant>> type = javaType("temporalType");
        Map<String, Instant> value = Map.of("observedAt", Instant.parse("2026-10-19T00:00:00.123Z"));

        String json = mapper.toString(value, type, options);

        assertThat(mapper.fromString(json, type, options)).isEqualTo(value);
        verifyNoInteractions(options);
    }

    @SuppressWarnings("unchecked")
    private static <T> JavaType<T> javaType(String field) throws NoSuchFieldException {
        var declaredType = HibernateJsonCompatibilityTest.class.getDeclaredField(field).getGenericType();
        return (JavaType<T>) new TypeConfiguration().getJavaTypeRegistry().resolveDescriptor(declaredType);
    }
}
