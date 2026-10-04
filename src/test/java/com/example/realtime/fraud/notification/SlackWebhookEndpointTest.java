package com.example.realtime.fraud.notification;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.*;

class SlackWebhookEndpointTest {
    static final String URL = "https://hooks.slack.com/services/TTEST/BTEST/NotARealSecret";
    @Test void validEndpointIsRedacted() {
        var endpoint = SlackWebhookEndpoint.parse(URL);
        assertThat(endpoint.uri().toString()).isEqualTo(URL);
        assertThat(endpoint.toString()).isEqualTo("SlackWebhookEndpoint[REDACTED]");
    }
    @ParameterizedTest @ValueSource(strings = {"", "not a URI secret", "http://hooks.slack.com/services/T/B/S",
            "https://hooks.slack.com.evil.invalid/services/T/B/S", "https://user@hooks.slack.com/services/T/B/S",
            "https://hooks.slack.com:443/services/T/B/S", "https://hooks.slack.com/services/T/B/S?secret=x",
            "https://hooks.slack.com/services/T/B/S#secret", "https://hooks.slack.com/services/T/B/%53",
            "https://127.0.0.1/services/T/B/S", "https://hooks.slack.com/services/T/B/../S",
            "https://hooks.slack.com/services/T/B/S/", "https://hooks.slack.com/services/T/B"})
    void rejectsUnsafeEndpointWithoutLeakingInput(String url) {
        assertThatThrownBy(() -> SlackWebhookEndpoint.parse(url)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid Slack webhook configuration").hasNoCause();
    }
    @Test void missingEndpointIsSafe() {
        assertThatThrownBy(() -> SlackWebhookEndpoint.parse(null))
                .hasMessage("Invalid Slack webhook configuration").hasNoCause();
    }
}
