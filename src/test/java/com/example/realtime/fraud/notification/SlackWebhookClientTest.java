package com.example.realtime.fraud.notification;

import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import java.io.IOException;
import java.net.ConnectException;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import org.mockito.ArgumentCaptor;
import static com.example.realtime.fraud.domain.NotificationFailure.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SlackWebhookClientTest {
    final HttpClient http = mock(HttpClient.class);
    final JsonMapper mapper = JsonMapper.builder().build();
    final SlackWebhookClient client = new SlackWebhookClient(SlackWebhookEndpoint.parse(SlackWebhookEndpointTest.URL),
            mapper, Duration.ofMillis(100), http);
    static HttpHeaders headers(Map<String, List<String>> values) { return HttpHeaders.of(values, (a, b) -> true); }
    // Typed matcher; any(HttpResponse.BodyHandler.class) is a raw type.
    static HttpResponse.BodyHandler<String> anyBodyHandler() { return any(); }

    @Test void sendsOneJsonPostWithBoundedTimeoutAndNoStateAccess() throws Exception {
        @SuppressWarnings("unchecked") var response = (HttpResponse<String>) mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("ok\n");
        when(response.headers()).thenReturn(headers(Map.of()));
        doReturn(CompletableFuture.completedFuture(response)).when(http).sendAsync(any(), anyBodyHandler());
        assertThat(client.send("알림 \"quoted\"\nline")).isEqualTo(SlackDeliveryResult.sent());
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(1)).sendAsync(request.capture(), anyBodyHandler());
        assertThat(request.getValue().method()).isEqualTo("POST");
        assertThat(request.getValue().timeout()).contains(Duration.ofMillis(100));
        assertThat(request.getValue().headers().firstValue("Content-Type")).contains("application/json; charset=utf-8");
        var subscriber = new SlackWebhookClient.LimitedBodySubscriber();
        request.getValue().bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<ByteBuffer>() {
            public void onSubscribe(Flow.Subscription s) { subscriber.onSubscribe(s); }
            public void onNext(ByteBuffer b) { subscriber.onNext(List.of(b)); }
            public void onError(Throwable t) { subscriber.onError(t); }
            public void onComplete() { subscriber.onComplete(); }
        });
        var json = mapper.readTree(subscriber.getBody().toCompletableFuture().get(1, TimeUnit.SECONDS));
        assertThat(json.path("text").asString()).isEqualTo("알림 \"quoted\"\nline");
        assertThat(json.path("mrkdwn").asBoolean()).isFalse();
        assertThat(json.path("unfurl_links").asBoolean()).isFalse();
    }

    @ParameterizedTest @CsvSource({"500,REMOTE_SERVER_ERROR,false", "503,REMOTE_SERVER_ERROR,false",
            "302,UNEXPECTED_RESPONSE,true", "204,UNEXPECTED_RESPONSE,true", "401,DESTINATION_REJECTED,true",
            "403,DESTINATION_REJECTED,true", "404,DESTINATION_REJECTED,true", "400,INVALID_REQUEST,false"})
    void classifiesStatusWithoutReturningResponseText(int status, String code, boolean stop) {
        var result = SlackWebhookClient.classify(status, "private-secret-body", headers(Map.of()));
        assertThat(result.failure().name()).isEqualTo(code);
        assertThat(result.stopDestination()).isEqualTo(stop);
        assertThat(result.toString()).doesNotContain("private-secret-body");
    }

    @Test void knownDestinationBodyOverridesGenericBadRequest() {
        assertThat(SlackWebhookClient.classify(400, "no_active_hooks", headers(Map.of())).failure())
                .isEqualTo(DESTINATION_REJECTED);
        assertThat(SlackWebhookClient.classify(400, "invalid_payload", headers(Map.of())).failure())
                .isEqualTo(INVALID_REQUEST);
        assertThat(SlackWebhookClient.classify(200, "not_ok", headers(Map.of())).delivered()).isFalse();
    }

    @ParameterizedTest @ValueSource(strings = {"0", "1", "120", " 30 "})
    void validRetryAfterIsPreserved(String header) {
        assertThat(SlackWebhookClient.classify(429, "ignored", headers(Map.of("Retry-After", List.of(header)))))
                .isEqualTo(SlackDeliveryResult.limited(Duration.ofSeconds(Long.parseLong(header.trim()))));
    }
    @ParameterizedTest @ValueSource(strings = {"", "-1", "+1", "1.5", "1,2", "tomorrow",
            "999999999999999999999999", "999999999999999999"})
    void invalidRetryAfterStopsRatherThanClamping(String header) {
        assertThat(SlackWebhookClient.classify(429, "ignored", headers(Map.of("Retry-After", List.of(header)))))
                .isEqualTo(SlackDeliveryResult.failed(INVALID_RETRY_AFTER, true));
    }
    @Test void absentOrRepeatedRetryAfterStops() {
        for (var h : List.of(headers(Map.of()), headers(Map.of("Retry-After", List.of("1", "2"))))) {
            assertThat(SlackWebhookClient.classify(429, "ignored", h).failure()).isEqualTo(INVALID_RETRY_AFTER);
        }
    }

    @Test void transportFailuresAreSanitizedWithoutRetries() {
        for (var failure : List.of(new ConnectException("secret-url"), new HttpConnectTimeoutException("secret-url"),
                new HttpTimeoutException("secret-url"), new IOException("secret-url"))) {
            reset(http);
            doReturn(CompletableFuture.failedFuture(failure)).when(http).sendAsync(any(), anyBodyHandler());
            var result = client.send("fixed message");
            assertThat(result.failure()).isEqualTo(failure instanceof ConnectException || failure instanceof HttpConnectTimeoutException
                    ? TRANSPORT_UNAVAILABLE : OUTCOME_UNKNOWN);
            assertThat(result.toString()).doesNotContain("secret-url");
            verify(http, times(1)).sendAsync(any(), anyBodyHandler());
        }
    }
    @Test void stalledResponseIsCancelled() {
        var pending = new CompletableFuture<HttpResponse<String>>();
        doReturn(pending).when(http).sendAsync(any(), anyBodyHandler());
        assertThat(client.send("fixed message").failure()).isEqualTo(OUTCOME_UNKNOWN);
        assertThat(pending.isCancelled()).isTrue();
    }
    @Test void interruptIsPreservedAndNothingIsSent() {
        Thread.currentThread().interrupt();
        try {
            assertThatThrownBy(() -> client.send("fixed message")).isInstanceOf(IllegalStateException.class).hasNoCause();
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
            verifyNoInteractions(http);
        } finally { Thread.interrupted(); }
    }
    @Test void invalidMessageAndRuntimeFailureCannotLeakSecrets() {
        assertThat(client.send("").failure()).isEqualTo(INVALID_REQUEST);
        assertThat(client.send("x".repeat(4001)).failure()).isEqualTo(INVALID_REQUEST);
        verifyNoInteractions(http);
        doThrow(new IllegalArgumentException("secret-url")).when(http).sendAsync(any(), anyBodyHandler());
        assertThatThrownBy(() -> client.send("message")).hasMessage("Slack transport execution failed").hasNoCause();
    }
    @Test void bodyLimitCancelsAndDoesNotRetainUnboundedData() {
        var subscriber = new SlackWebhookClient.LimitedBodySubscriber();
        var subscription = mock(Flow.Subscription.class);
        subscriber.onSubscribe(subscription);
        subscriber.onNext(List.of(ByteBuffer.wrap(new byte[4096])));
        subscriber.onNext(List.of(ByteBuffer.wrap(new byte[1])));
        verify(subscription).cancel();
        assertThatThrownBy(() -> subscriber.getBody().toCompletableFuture().join())
                .hasCauseInstanceOf(SlackWebhookClient.ResponseTooLarge.class);
    }
    @Test void resultRejectsContradictoryStates() {
        assertThatThrownBy(() -> new SlackDeliveryResult(true, INVALID_REQUEST, null, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SlackDeliveryResult(false, null, null, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SlackDeliveryResult.limited(Duration.ofSeconds(-1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SlackDeliveryResult.failed(RATE_LIMITED, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SlackDeliveryResult.failed(OUTCOME_UNKNOWN, true)).isInstanceOf(IllegalArgumentException.class);
    }
}
