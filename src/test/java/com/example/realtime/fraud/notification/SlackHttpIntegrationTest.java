package com.example.realtime.fraud.notification;

import tools.jackson.databind.json.JsonMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import java.net.*;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static com.example.realtime.fraud.domain.NotificationFailure.*;

/** Real loopback HTTP; production endpoint validation remains unchanged. */
class SlackHttpIntegrationTest {
    HttpServer server;
    ExecutorService executor;
    SlackWebhookClient client;
    final AtomicInteger calls = new AtomicInteger();
    final AtomicReference<String> body = new AtomicReference<>();
    final AtomicReference<String> method = new AtomicReference<>();
    volatile int status = 200;
    volatile String response = "ok";
    volatile String retryAfter;
    volatile boolean stall;
    final CountDownLatch release = new CountDownLatch(1);
    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.createContext("/test", exchange -> {
            calls.incrementAndGet();
            method.set(exchange.getRequestMethod());
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            if (retryAfter != null) exchange.getResponseHeaders().add("Retry-After", retryAfter);
            if (status == 302) exchange.getResponseHeaders().add("Location", "/redirect-target");
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            try {
                if (stall) release.await(5, TimeUnit.SECONDS);
                exchange.getResponseBody().write(bytes);
            } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            finally { exchange.close(); }
        });
        server.createContext("/redirect-target", exchange -> { calls.incrementAndGet(); exchange.close(); });
        server.start();
        var endpoint = mock(SlackWebhookEndpoint.class);
        when(endpoint.uri()).thenReturn(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/test"));
        client = new SlackWebhookClient(endpoint, JsonMapper.builder().build(), Duration.ofMillis(800),
                HttpClient.newBuilder().connectTimeout(Duration.ofMillis(300)).followRedirects(HttpClient.Redirect.NEVER).build());
    }
    @AfterEach void stop() {
        release.countDown();
        if (client != null) client.close();
        if (server != null) server.stop(0);
        if (executor != null) executor.shutdownNow();
    }
    @Test void postsJsonAndWaitsForSuccessBody() throws Exception {
        assertThat(client.send("합성 알림").delivered()).isTrue();
        assertThat(method.get()).isEqualTo("POST");
        var json = JsonMapper.builder().build().readTree(body.get());
        assertThat(json.path("text").asString()).isEqualTo("합성 알림");
        assertThat(json.path("mrkdwn").asBoolean()).isFalse();
        assertThat(calls.get()).isEqualTo(1);
    }
    @Test void honors429WithoutClientRetry() {
        status = 429; retryAfter = "120";
        var result = client.send("test");
        assertThat(result.failure()).isEqualTo(RATE_LIMITED);
        assertThat(result.retryAfter()).isEqualTo(Duration.ofSeconds(120));
        assertThat(calls.get()).isEqualTo(1);
    }
    @Test void missing429HeaderStopsDestination() {
        status = 429;
        assertThat(client.send("test")).isEqualTo(SlackDeliveryResult.failed(INVALID_RETRY_AFTER, true));
    }
    @Test void doesNotFollowRedirect() {
        status = 302;
        assertThat(client.send("test").stopDestination()).isTrue();
        assertThat(calls.get()).isEqualTo(1);
    }
    @Test void realServerErrorIsClassifiedWithoutRetry() {
        status = 503;
        assertThat(client.send("test").failure()).isEqualTo(REMOTE_SERVER_ERROR);
        assertThat(calls.get()).isEqualTo(1);
    }
    @Test void stalledResponseBodyHasBoundedWait() {
        stall = true;
        long start = System.nanoTime();
        assertThat(client.send("test").failure()).isEqualTo(OUTCOME_UNKNOWN);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(4));
    }
    @Test void oversizedResponseStopsDestination() {
        response = "x".repeat(5000);
        assertThat(client.send("test")).isEqualTo(SlackDeliveryResult.failed(UNEXPECTED_RESPONSE, true));
    }
}
