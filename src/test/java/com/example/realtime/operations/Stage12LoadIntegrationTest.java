package com.example.realtime.operations;

import com.example.realtime.support.KafkaTestcontainersConfiguration;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import tools.jackson.databind.json.JsonMapper;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.MethodOrderer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.testcontainers.kafka.ConfluentKafkaContainer;
import org.testcontainers.containers.GenericContainer;
import static org.awaitility.Awaitility.await;
import static com.example.realtime.operations.Stage12Workload.*;
import static org.assertj.core.api.Assertions.assertThat;

/** Opt-in S1-S5 acceptance. Faults affect only this context's disposable containers. */
@Tag("stage12-load")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Import({PostgreSqlTestcontainersConfiguration.class, KafkaTestcontainersConfiguration.class,
        Stage12LoadIntegrationTest.Topics.class})
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1", "spring.config.import=",
        "spring.datasource.hikari.connection-timeout=1000",
        "spring.datasource.hikari.validation-timeout=500",
        "spring.datasource.hikari.data-source-properties.socketTimeout=2",
        "spring.kafka.consumer.group-id=stage12-baseline", "spring.kafka.listener.concurrency=1",
        "app.kafka.topics.transfer-command=transfer-command", "app.kafka.topics.transfer-command-dlt=transfer-command-dlt",
        "app.kafka.consumer.transfer-command.enabled=true", "app.fds.aggregation.enabled=false",
        "app.fds.recovery.enabled=false", "app.fds.manual.enabled=false",
        "app.notification.enabled=false", "app.notification.dispatch.enabled=false",
        "app.notification.manual.enabled=false"})
class Stage12LoadIntegrationTest {
    private static final String OPERATOR = token();
    private static final String READER = token();
    @DynamicPropertySource static void credentials(DynamicPropertyRegistry registry) {
        registry.add("app.security.operator-token-sha256", () -> digest(OPERATOR));
        registry.add("app.security.reader-token-sha256", () -> digest(READER));
    }
    @LocalServerPort int port;
    @Autowired DataSource source;
    @Autowired PostgreSQLContainer postgres;
    @Autowired ConfluentKafkaContainer kafka;
    @Autowired JsonMapper json;

    @Test @Order(2) void concentratedAndDistributedBaselinesWithIndependentWarmupAccounts() throws Exception {
        // Fail before inserting anything unless the effective DB is our own Testcontainer.
        try (var connection = source.getConnection()) {
            assertThat(connection.getMetaData().getURL().equals(postgres.getJdbcUrl())).isTrue();
        }
        var jdbc = new JdbcTemplate(source);
        jdbc.setQueryTimeout(2);
        var named = new NamedParameterJdbcTemplate(jdbc);
        var readOnly = new TransactionTemplate(new DataSourceTransactionManager(source));
        readOnly.setReadOnly(true);
        readOnly.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        readOnly.setTimeout(2);
        var output = Path.of("build", "stage12-load", UUID.randomUUID().toString());
        Files.createDirectories(output);
        // Allowlisted metadata only: no environment dump, configuration, headers, body or errors.
        json.writeValue(output.resolve("environment.json").toFile(), Map.of(
                "startedAt", Instant.now().toString(), "javaVersion", System.getProperty("java.version"),
                "processors", Runtime.getRuntime().availableProcessors(), "maxHeapBytes", Runtime.getRuntime().maxMemory(),
                "consumerConcurrency", 1, "partitions", 3, "pollIntervalMillis", 500,
                "databaseImage", "postgres:16.4-alpine", "kafkaImage", "confluentinc/cp-kafka:7.6.1",
                "scope", "S2 only; one JVM; FDS/notification disabled; database grows between rounds"));
        try (var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER).build()) {
            Stage12LoadRunner.Gateway gateway = new Stage12LoadRunner.Gateway() {
                @Override public int post(TransferCommand command, Duration budget) throws Exception {
                    var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/transfers"))
                            .timeout(budget).header("Authorization", "Bearer " + OPERATOR)
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(command))).build();
                    return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
                }
                @Override public Snapshot read(Fixture fixture, Duration budget) {
                    readOnly.setTimeout(Math.max(1, (int) Math.min(2, (budget.toMillis() + 999) / 1000)));
                    return readOnly.execute(status -> {
                        var completed = named.query("""
                                SELECT request_id, source_account_id, target_account_id, amount
                                FROM account_transfer WHERE status='COMPLETED' AND request_id IN (:ids)
                                """, Map.of("ids", fixture.commands().stream().map(TransferCommand::requestId).toList()),
                                (rs, row) -> new TransferCommand(rs.getObject(1, UUID.class), rs.getLong(2),
                                        rs.getLong(3), rs.getBigDecimal(4)));
                        var balances = new HashMap<Long, BigDecimal>();
                        named.query("SELECT id, balance FROM account WHERE id IN (:ids)",
                                Map.of("ids", fixture.initialBalances().keySet()),
                                (org.springframework.jdbc.core.RowCallbackHandler) rs -> balances.put(rs.getLong(1), rs.getBigDecimal(2)));
                        return new Snapshot(completed, balances);
                    });
                }
            };
            var runner = new Stage12LoadRunner();
            for (int repetition = 1; repetition <= 3; repetition++) {
                var patterns = repetition % 2 == 1 ? List.of(Pattern.CONCENTRATED, Pattern.DISTRIBUTED)
                        : List.of(Pattern.DISTRIBUTED, Pattern.CONCENTRATED);
                for (int concurrency : new int[]{1, 8}) for (var pattern : patterns) {
                    String label = repetition + "-" + concurrency + "-" + pattern;
                    runAndRecord(runner, gateway, seed(jdbc, pattern, 20), concurrency, output, label + "-warmup");
                    runAndRecord(runner, gateway, seed(jdbc, pattern, 200), concurrency, output, label);
                }
            }
        }
    }

    @Test @Order(1) void realHttpSecurityAndOperations() throws Exception {
        assertThat(request("GET", "/actuator/health/liveness", null, null).statusCode()).isEqualTo(200);
        assertThat(request("GET", "/actuator/info", null, null).statusCode()).isEqualTo(401);
        assertThat(request("POST", "/api/accounts", READER, Map.of()).statusCode()).isEqualTo(403);
        for (var credential : List.of(READER, OPERATOR)) {
            assertThat(request("GET", "/actuator/health/readiness", credential, null).statusCode()).isEqualTo(200);
            var info = request("GET", "/actuator/info", credential, null);
            assertThat(info.statusCode()).isEqualTo(200);
            assertThat(json.readTree(info.body()).at("/backlog/snapshot/fds/status").asString()).isEqualTo("AVAILABLE");
            assertThat(request("GET", "/actuator/metrics", credential, null).statusCode()).isEqualTo(403);
        }
        var jdbc = testJdbc();
        var fixture = seed(jdbc, Pattern.CONCENTRATED, 1);
        var command = fixture.commands().getFirst();
        assertThat(request("POST", "/api/transfers", OPERATOR, command).statusCode()).isEqualTo(202);
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(jdbc.queryForObject("SELECT count(*) FROM account_transfer WHERE request_id=? AND status='COMPLETED'",
                        Integer.class, command.requestId())).isEqualTo(1));
        var result = request("GET", "/api/transfers/requests/" + command.requestId(), READER, null);
        assertThat(result.statusCode()).isEqualTo(200);
        assertThat(json.readTree(result.body()).path("transferStatus").asString()).isEqualTo("COMPLETED");
        assertThat(request("GET", "/actuator/metrics/fds.transfer.request", READER, null).statusCode()).isEqualTo(200);
        for (var metric : List.of("fds.transfer.request", "fds.transfer.consume", "fds.processing", "fds.transfer.retry")) {
            for (var credential : List.of(READER, OPERATOR)) {
                assertThat(request("GET", "/actuator/metrics/" + metric, credential, null).statusCode()).isIn(200, 404);
            }
        }
    }

    @Test @Order(3) void duplicateHttpRequestsAndInsufficientBalance() throws Exception {
        var jdbc = testJdbc();
        var command = seed(jdbc, Pattern.CONCENTRATED, 1).commands().getFirst();
        try (var pool = Executors.newFixedThreadPool(8)) {
            var calls = new ArrayList<Future<Integer>>();
            for (int i = 0; i < 20; i++) calls.add(pool.submit(() -> request("POST", "/api/transfers", OPERATOR, command).statusCode()));
            for (var call : calls) assertThat(call.get(20, TimeUnit.SECONDS)).isEqualTo(202);
        }
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM account_transfer WHERE request_id=?", Integer.class, command.requestId())).isEqualTo(1));
        assertThat(jdbc.queryForObject("SELECT balance FROM account WHERE id=?", BigDecimal.class, command.sourceAccountId()))
                .isEqualByComparingTo("99999.00");
        var rejected = new TransferCommand(UUID.randomUUID(), command.sourceAccountId(), command.targetAccountId(), new BigDecimal("999999.00"));
        assertThat(request("POST", "/api/transfers", OPERATOR, rejected).statusCode()).isEqualTo(202);
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM audit_log WHERE request_id=? AND event_type='DLT_PUBLISHED'", Integer.class, rejected.requestId())).isEqualTo(1));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM account_transfer WHERE request_id=?", Integer.class, rejected.requestId())).isZero();
        assertThat(jdbc.queryForObject("SELECT balance FROM account WHERE id=?", BigDecimal.class, command.targetAccountId()))
                .isEqualByComparingTo("100001.00");
    }

    @Test @Order(4) void ownedDatabaseOutageAndRecovery() throws Exception {
        var pool = source.unwrap(com.zaxxer.hikari.HikariDataSource.class);
        assertThat(pool.getConnectionTimeout()).isEqualTo(1000);
        assertThat(pool.getValidationTimeout()).isEqualTo(500);
        var command = seed(testJdbc(), Pattern.CONCENTRATED, 1).commands().getFirst();
        request("GET", "/actuator/info", READER, null);
        Thread.sleep(10_100); // Expire the real ten-second cache before injecting the outage.
        stopped(postgres, () -> {
            assertThat(request("GET", "/actuator/health/liveness", null, null).statusCode()).isEqualTo(200);
            assertThat(request("GET", "/actuator/health/readiness", READER, null).statusCode()).isEqualTo(503);
            assertThat(request("GET", "/api/transfers/requests/" + command.requestId(), READER, null).statusCode()).isEqualTo(503);
            var info = json.readTree(request("GET", "/actuator/info", READER, null).body());
            assertThat(info.at("/backlog/snapshot/fds/status").asString()).isEqualTo("UNKNOWN");
            assertThat(info.at("/backlog/snapshot/fds/count").isNull()).isTrue();
        });
        await().atMost(Duration.ofSeconds(60)).untilAsserted(() ->
                assertThat(request("GET", "/actuator/health/readiness", READER, null).statusCode()).isEqualTo(200));
        assertThat(request("POST", "/api/transfers", OPERATOR, command).statusCode()).isEqualTo(202);
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(testJdbc().queryForObject(
                "SELECT count(*) FROM account_transfer WHERE request_id=?", Integer.class, command.requestId())).isEqualTo(1));
    }

    @Test @Order(5) void ownedKafkaOutageAndSameIdRetry() throws Exception {
        var command = seed(testJdbc(), Pattern.CONCENTRATED, 1).commands().getFirst();
        stopped(kafka, () -> {
            assertThat(request("POST", "/api/transfers", OPERATOR, command).statusCode()).isEqualTo(503);
            assertThat(request("GET", "/actuator/health/liveness", null, null).statusCode()).isEqualTo(200);
        });
        await().pollInterval(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(90)).untilAsserted(() ->
                assertThat(request("POST", "/api/transfers", OPERATOR, command).statusCode()).isEqualTo(202));
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(testJdbc().queryForObject(
                "SELECT count(*) FROM account_transfer WHERE request_id=?", Integer.class, command.requestId())).isEqualTo(1));
        assertThat(testJdbc().queryForObject("SELECT balance FROM account WHERE id=?", BigDecimal.class, command.sourceAccountId()))
                .isEqualByComparingTo("99999.00");
    }

    private JdbcTemplate testJdbc() { var jdbc = new JdbcTemplate(source); jdbc.setQueryTimeout(2); return jdbc; }
    private HttpResponse<String> request(String method, String path, String credential, Object body) throws Exception {
        try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()) {
            var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(12));
            if (credential != null) builder.header("Authorization", "Bearer " + credential);
            builder.header("Content-Type", "application/json").method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
            return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        }
    }
    @FunctionalInterface interface CheckedAction { void run() throws Exception; }
    private static void stopped(GenericContainer<?> owned, CheckedAction action) throws Exception {
        var restored = new AtomicBoolean();
        Runnable restore = () -> { if (restored.compareAndSet(false, true)) owned.getDockerClient().unpauseContainerCmd(owned.getContainerId()).exec(); };
        try (var watchdog = Executors.newSingleThreadScheduledExecutor()) {
            // Keep the container and its random host port intact while stopping all replies.
            owned.getDockerClient().pauseContainerCmd(owned.getContainerId()).exec();
            watchdog.schedule(restore, 15, TimeUnit.SECONDS);
            try { action.run(); }
            finally { restore.run(); watchdog.shutdownNow(); }
        }
    }

    private void runAndRecord(Stage12LoadRunner runner, Stage12LoadRunner.Gateway gateway, Fixture fixture,
            int concurrency, Path output, String label) throws Exception {
        json.writeValue(output.resolve(label + "-fixture.json").toFile(), fixture);
        var result = runner.run(fixture, concurrency, Duration.ofSeconds(120), gateway);
        json.writeValue(output.resolve(label + "-result.json").toFile(), result);
        assertThat(result.status()).as("Safe summary saved under build/stage12-load; stop on first non-PASS")
                .isEqualTo("PASS");
    }

    private static Fixture seed(JdbcTemplate jdbc, Pattern pattern, int count) {
        var run = UUID.randomUUID();
        var ids = new ArrayList<Long>();
        for (int i = 0; i < 20; i++) {
            ids.add(jdbc.queryForObject("INSERT INTO account(account_number, balance) VALUES (?, ?) RETURNING id",
                    Long.class, "s12-" + run + "-" + i, INITIAL_BALANCE));
        }
        return Stage12Workload.create(run, pattern, ids, count);
    }

    private static String token() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
    private static String digest(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception unavailable) { throw new IllegalStateException("SHA-256 unavailable"); }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Topics {
        @Bean NewTopic commandTopic() { return TopicBuilder.name("transfer-command").partitions(3).replicas(1).build(); }
        @Bean NewTopic deadLetterTopic() { return TopicBuilder.name("transfer-command-dlt").partitions(3).replicas(1).build(); }
    }
}
