package com.example.realtime.fraud.notification;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.net.ConnectException;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.*;
import static com.example.realtime.fraud.domain.NotificationFailure.*;

/** One application-level request, no DB access or retry loop. Never log raw transport errors. */
public final class SlackWebhookClient implements AutoCloseable {
    private static final Set<String> DESTINATION_ERRORS = Set.of("action_prohibited", "channel_is_archived",
            "invalid_token", "no_active_hooks", "no_service", "no_service_id", "no_team",
            "posting_to_general_channel_denied", "team_disabled", "user_not_found", "channel_not_found");
    private static final Set<String> INPUT_ERRORS = Set.of("invalid_payload", "no_text", "too_many_attachments");
    private final HttpClient http;
    private final SlackWebhookEndpoint endpoint;
    private final ObjectMapper mapper;
    private final Duration timeout;

    public SlackWebhookClient(SlackWebhookEndpoint endpoint, ObjectMapper mapper, NotificationProperties policy) {
        this(endpoint, mapper, policy.requestTimeout(), HttpClient.newBuilder()
                .connectTimeout(policy.connectTimeout()).followRedirects(HttpClient.Redirect.NEVER).build());
    }

    // Package-private transport injection for offline tests, not an alternate production URL.
    SlackWebhookClient(SlackWebhookEndpoint endpoint, ObjectMapper mapper, Duration timeout, HttpClient http) {
        this.endpoint = java.util.Objects.requireNonNull(endpoint);
        this.mapper = java.util.Objects.requireNonNull(mapper);
        this.timeout = java.util.Objects.requireNonNull(timeout);
        this.http = java.util.Objects.requireNonNull(http);
    }

    /** Input is the fixed formatter output, not user-provided Slack markup. */
    public SlackDeliveryResult send(String message) {
        if (message == null || message.isBlank() || message.length() > 4000) {
            return SlackDeliveryResult.failed(INVALID_REQUEST, false);
        }
        if (Thread.currentThread().isInterrupted()) throw interrupted();
        final String json;
        try {
            json = mapper.writeValueAsString(Map.of("text", message, "mrkdwn", false,
                    "unfurl_links", false, "unfurl_media", false));
        } catch (JsonProcessingException failure) {
            return SlackDeliveryResult.failed(INVALID_REQUEST, false);
        }
        var request = HttpRequest.newBuilder(endpoint.uri()).timeout(timeout)
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8)).build();
        CompletableFuture<HttpResponse<String>> pending = null;
        try {
            pending = http.sendAsync(request, ignored -> new LimitedBodySubscriber());
            // Covers the complete response body as well as headers; bounded even for a stalled body.
            var response = pending.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            return classify(response.statusCode(), response.body(), response.headers());
        } catch (InterruptedException failure) {
            if (pending != null) pending.cancel(true);
            Thread.currentThread().interrupt();
            throw interrupted();
        } catch (TimeoutException failure) {
            if (pending != null) pending.cancel(true);
            return SlackDeliveryResult.failed(OUTCOME_UNKNOWN, false);
        } catch (ExecutionException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof CompletionException && cause.getCause() != null) cause = cause.getCause();
            if (cause instanceof ResponseTooLarge) return SlackDeliveryResult.failed(UNEXPECTED_RESPONSE, true);
            if (cause instanceof HttpConnectTimeoutException || cause instanceof ConnectException) {
                return SlackDeliveryResult.failed(TRANSPORT_UNAVAILABLE, false);
            }
            return SlackDeliveryResult.failed(OUTCOME_UNKNOWN, false);
        } catch (RuntimeException failure) {
            if (pending != null) pending.cancel(true);
            // Do not expose client/request exception causes containing the webhook URL.
            throw new IllegalStateException("Slack transport execution failed");
        }
    }

    static SlackDeliveryResult classify(int status, String body, HttpHeaders headers) {
        if (status == 429) {
            List<String> values = headers.allValues("Retry-After");
            try {
                if (values.size() != 1) throw new IllegalArgumentException();
                String value = values.getFirst().trim();
                if (!value.matches("[0-9]{1,18}")) throw new IllegalArgumentException();
                long seconds = Long.parseLong(value);
                // Conservative application date range; never clamp and send earlier than requested.
                if (Instant.now().plusSeconds(seconds).isAfter(Instant.parse("9999-12-31T23:59:59Z"))) {
                    throw new IllegalArgumentException();
                }
                return SlackDeliveryResult.limited(Duration.ofSeconds(seconds));
            } catch (RuntimeException invalid) {
                return SlackDeliveryResult.failed(INVALID_RETRY_AFTER, true);
            }
        }
        if (status >= 500 && status <= 599) return SlackDeliveryResult.failed(REMOTE_SERVER_ERROR, false);
        if (body == null || body.length() > 4096) return SlackDeliveryResult.failed(UNEXPECTED_RESPONSE, true);
        String code = body.trim();
        if (status == 200 && "ok".equals(code)) return SlackDeliveryResult.sent();
        if (status >= 400 && status <= 499) {
            if (DESTINATION_ERRORS.contains(code) || status == 401 || status == 403 || status == 404 || status == 410) {
                return SlackDeliveryResult.failed(DESTINATION_REJECTED, true);
            }
            if (INPUT_ERRORS.contains(code) || status == 400 || status == 413 || status == 422) {
                return SlackDeliveryResult.failed(INVALID_REQUEST, false);
            }
        }
        return SlackDeliveryResult.failed(UNEXPECTED_RESPONSE, true);
    }

    private static IllegalStateException interrupted() {
        return new IllegalStateException("Slack delivery interrupted; inspect persisted state");
    }

    @Override public void close() { http.shutdownNow(); }

    static final class ResponseTooLarge extends RuntimeException {
        ResponseTooLarge() { super("Slack response limit exceeded"); }
    }

    static final class LimitedBodySubscriber implements HttpResponse.BodySubscriber<String> {
        private final CompletableFuture<String> result = new CompletableFuture<>();
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private Flow.Subscription subscription;
        @Override public CompletionStage<String> getBody() { return result; }
        @Override public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            subscription.request(1);
        }
        @Override public void onNext(List<ByteBuffer> buffers) {
            if (result.isDone()) return;
            for (ByteBuffer buffer : buffers) {
                if (buffer.remaining() > 4096 - bytes.size()) {
                    subscription.cancel();
                    result.completeExceptionally(new ResponseTooLarge());
                    return;
                }
                byte[] chunk = new byte[buffer.remaining()];
                buffer.get(chunk);
                bytes.writeBytes(chunk);
            }
            subscription.request(1);
        }
        @Override public void onError(Throwable failure) { result.completeExceptionally(failure); }
        @Override public void onComplete() { result.complete(bytes.toString(StandardCharsets.UTF_8)); }
    }
}
