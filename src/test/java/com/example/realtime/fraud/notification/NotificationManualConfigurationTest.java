package com.example.realtime.fraud.notification;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.assertj.core.api.Assertions.*;

class NotificationManualConfigurationTest {
    MockEnvironment valid() {
        return new MockEnvironment().withProperty("spring.main.web-application-type", "none")
                .withProperty("app.notification.enabled", "true")
                .withProperty("app.notification.manual.workers-stopped", "true")
                .withProperty("app.notification.manual.duplicate-risk-accepted", "true");
    }
    @Test void isolatedModeRequired() {
        NotificationManualConfiguration.validateMode(valid());
        for (String key : new String[]{"app.notification.dispatch.enabled", "app.fds.manual.enabled",
                "app.fds.recovery.enabled", "app.kafka.consumer.transfer-command.enabled"}) {
            assertThatThrownBy(() -> NotificationManualConfiguration.validateMode(valid().withProperty(key, "true")))
                    .isInstanceOf(IllegalStateException.class);
        }
        assertThatThrownBy(() -> NotificationManualConfiguration.validateMode(new MockEnvironment()))
                .isInstanceOf(IllegalStateException.class);
    }
    @Test void idMustBeConfirmedAndLabelReasonRestricted() {
        var env = valid().withProperty("app.notification.manual.alert-id", "7")
                .withProperty("app.notification.manual.confirm-alert-id", "7")
                .withProperty("app.notification.manual.operator-id", "operator-1")
                .withProperty("app.notification.manual.reason", "DELIVERY_REVIEWED");
        assertThat(NotificationManualConfiguration.request(env).alertId()).isEqualTo(7);
        env.withProperty("app.notification.manual.confirm-alert-id", "8");
        assertThatThrownBy(() -> NotificationManualConfiguration.request(env)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new NotificationManualRequest(7, "secret\nurl", NotificationManualRequest.Reason.DELIVERY_REVIEWED))
                .isInstanceOf(IllegalArgumentException.class);
    }
    @Test void authorizationRejectsWrongSecretAndClearsInput() throws Exception {
        String secret = "a".repeat(40);
        String hash = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(secret.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        char[] input = secret.toCharArray();
        com.example.realtime.fraud.service.FdsManualAuthorization.verify(hash, input);
        assertThat(input).containsOnly('\0');
        char[] wrong = "b".repeat(40).toCharArray();
        assertThatThrownBy(() -> com.example.realtime.fraud.service.FdsManualAuthorization.verify(hash, wrong))
                .isInstanceOf(SecurityException.class);
        assertThat(wrong).containsOnly('\0');
    }
}
