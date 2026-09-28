package com.example.realtime.fraud.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.env.MockEnvironment;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class FdsManualConfigurationTest {
    @Test void disabledByDefault() {
        new ApplicationContextRunner().withUserConfiguration(FdsManualConfiguration.class)
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean("fdsManualRunner"));
    }

    @Test void allowedModeRegistersRunnerButDoesNotExecute() {
        var processing = mock(FdsProcessingService.class);
        new ApplicationContextRunner().withUserConfiguration(FdsManualConfiguration.class)
                .withBean(FdsProcessingService.class, () -> processing)
                .withPropertyValues("app.fds.manual.enabled=true", "spring.main.web-application-type=none",
                        "app.fds.aggregation.enabled=true", "app.fds.recovery.enabled=false",
                        "app.kafka.consumer.transfer-command.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed().hasBean("fdsManualRunner");
                    verifyNoInteractions(processing);
                });
    }

    @ParameterizedTest @ValueSource(strings = {"spring.main.web-application-type", "app.fds.aggregation.enabled",
            "app.fds.recovery.enabled", "app.kafka.consumer.transfer-command.enabled"})
    void refusesUnsafeProcessMode(String property) {
        var env = new MockEnvironment().withProperty("spring.main.web-application-type", "none")
                .withProperty("app.fds.aggregation.enabled", "true");
        env.setProperty(property, property.equals("app.fds.aggregation.enabled") ? "false" : "true");
        assertThatThrownBy(() -> FdsManualConfiguration.validateMode(env)).isInstanceOf(IllegalStateException.class);
    }

    @Test void authorizationRequiresSecretAndWipesProvidedArray() throws Exception {
        String secret = "test-only-long-secret-01234567890123456789";
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8)));
        char[] good = secret.toCharArray();
        FdsManualAuthorization.verify(digest, good);
        assertThat(good).containsOnly('\0');
        char[] bad = "wrong-long-secret-012345678901234567890123".toCharArray();
        assertThatThrownBy(() -> FdsManualAuthorization.verify(digest, bad)).isInstanceOf(SecurityException.class);
        assertThat(bad).containsOnly('\0');
        assertThatThrownBy(() -> FdsManualAuthorization.verify(null, secret.toCharArray())).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> FdsManualAuthorization.verify(digest, "short".toCharArray())).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> FdsManualAuthorization.verify(digest, null)).isInstanceOf(SecurityException.class);
    }

    @Test void rejectsUnsafeAuditInputs() {
        assertThatThrownBy(() -> new FdsManualRequest(1, "secret\ntext", FdsManualRequest.Reason.REDIS_RESTORED))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FdsManualRequest(0, "operator", FdsManualRequest.Reason.REDIS_RESTORED))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
