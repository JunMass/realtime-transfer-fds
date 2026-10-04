package com.example.realtime.fraud.notification;

import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.fraud.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static com.example.realtime.fraud.domain.NotificationFailure.*;

@ActiveProfiles("test")
@Import(PostgreSqlTestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "app.notification.enabled=true", "app.notification.dispatch.enabled=false"})
class NotificationIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired NotificationStateService states;
    @Autowired NotificationDispatchService dispatcher;
    @Autowired FraudAlertRepository alerts;
    @Autowired NotificationDestinationRepository destinations;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoBean SlackWebhookClient client;
    long source, target, transfer, id;
    @BeforeEach void seed() {
        reset(client);
        source = jdbc.queryForObject("INSERT INTO account(account_number,balance) VALUES (?,10000) RETURNING id", Long.class, UUID.randomUUID().toString());
        target = jdbc.queryForObject("INSERT INTO account(account_number,balance) VALUES (?,10000) RETURNING id", Long.class, UUID.randomUUID().toString());
        transfer = jdbc.queryForObject("""
                INSERT INTO account_transfer(request_id,source_account_id,target_account_id,amount,status,fds_status,completed_at)
                VALUES (?,?,?,100,'COMPLETED','PENDING',clock_timestamp()) RETURNING id
                """, Long.class, UUID.randomUUID(), source, target);
        id = jdbc.queryForObject("""
                INSERT INTO fraud_alert(transfer_id,account_id,rule_code,risk_score,evidence,status,notification_status)
                VALUES (?,?,'HIGH_FREQUENCY',40,'{"historyStatus":"WARMING_UP"}','OPEN','PENDING') RETURNING id
                """, Long.class, transfer, source);
        jdbc.update("UPDATE notification_destination SET stopped=false,stop_reason=NULL,next_allowed_at=NULL");
    }
    @AfterEach void cleanup() {
        jdbc.execute("ALTER TABLE audit_log DROP CONSTRAINT IF EXISTS test_notification_audit_failure");
        jdbc.update("DELETE FROM audit_log WHERE error_message LIKE ?", "alertId=" + id + ";%");
        jdbc.update("DELETE FROM fraud_alert WHERE id=?", id);
        jdbc.update("DELETE FROM account_transfer WHERE id=?", transfer);
        jdbc.update("DELETE FROM account WHERE id IN (?,?)", source, target);
        jdbc.update("UPDATE notification_destination SET stopped=false,stop_reason=NULL,next_allowed_at=NULL");
    }
    NotificationManualRequest request() { return new NotificationManualRequest(id, "integration", NotificationManualRequest.Reason.DELIVERY_REVIEWED); }
    String status() { return jdbc.queryForObject("SELECT notification_status FROM fraud_alert WHERE id=?", String.class, id); }
    void expire() {
        jdbc.update("UPDATE fraud_alert SET notification_started_at=clock_timestamp()-interval '2 minutes',notification_lease_until=clock_timestamp()-interval '1 minute' WHERE id=?", id);
    }
    void terminalFailure() {
        var attempt = states.begin(id).orElseThrow();
        states.finish(attempt, SlackDeliveryResult.failed(DESTINATION_REJECTED, true));
        states.resumeDestination(request());
        jdbc.update("UPDATE notification_destination SET next_allowed_at=NULL");
    }
    @Test void claimCommitsBeforeHttpAndHttpRunsOutsideTransaction() {
        when(client.send(anyString())).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(status()).isEqualTo("PROCESSING");
            assertThat(jdbc.queryForObject("SELECT notification_attempt_count FROM fraud_alert WHERE id=?", Integer.class, id)).isEqualTo(1);
            return SlackDeliveryResult.sent();
        });
        dispatcher.dispatch(id);
        assertThat(status()).isEqualTo("SENT");
        dispatcher.dispatch(id);
        verify(client, times(1)).send(anyString());
        assertThat(jdbc.queryForObject("SELECT balance FROM account WHERE id=?", java.math.BigDecimal.class, source)).isEqualByComparingTo("10000");
        assertThat(jdbc.queryForObject("SELECT status FROM account_transfer WHERE id=?", String.class, transfer)).isEqualTo("COMPLETED");
    }
    @Test void simultaneousClaimsHaveOneOwner() throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            var gate = new CountDownLatch(1);
            Callable<Boolean> claim = () -> { gate.await(); return states.begin(id).isPresent(); };
            var first = pool.submit(claim); var second = pool.submit(claim); gate.countDown();
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
    }
    @Test void exhausted429StillPersistsGlobalCooldownAcrossNewServiceInstance() {
        jdbc.update("UPDATE fraud_alert SET notification_attempt_count=2 WHERE id=?", id);
        var attempt = states.begin(id).orElseThrow();
        states.finish(attempt, SlackDeliveryResult.limited(Duration.ofSeconds(120)));
        assertThat(jdbc.queryForObject("SELECT notification_next_retry_at IS NULL FROM fraud_alert WHERE id=?", Boolean.class, id)).isTrue();
        assertThat(jdbc.queryForObject("SELECT next_allowed_at > clock_timestamp()+interval '110 seconds' FROM notification_destination", Boolean.class)).isTrue();
        var fresh = new NotificationStateService(alerts, destinations, jdbc, NotificationStateServiceTest.policy(true), new SlackMessageFormatter());
        new TransactionTemplate(transactionManager).executeWithoutResult(tx -> assertThat(fresh.begin(id)).isEmpty());
    }
    @Test void expiryStopsDestinationAndLateResultCannotOverwriteAlert() {
        var attempt = states.begin(id).orElseThrow(); expire();
        assertThat(states.recoverExpired()).isEqualTo(1);
        assertThat(status()).isEqualTo("FAILED");
        assertThat(states.finish(attempt, SlackDeliveryResult.limited(Duration.ofSeconds(90)))).isFalse();
        assertThat(status()).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT stopped FROM notification_destination", Boolean.class)).isTrue();
        states.resumeDestination(request());
        assertThat(states.begin(id)).isEmpty();
    }
    @Test void manualClaimAndAuditFailureRollBackTogether() {
        terminalFailure();
        jdbc.execute("ALTER TABLE audit_log ADD CONSTRAINT test_notification_audit_failure CHECK(event_type <> 'NOTIFICATION_MANUAL_STARTED')");
        assertThatThrownBy(() -> states.beginManual(request())).isInstanceOf(RuntimeException.class);
        assertThat(status()).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT notification_manual_used FROM fraud_alert WHERE id=?", Boolean.class, id)).isFalse();
        verifyNoInteractions(client);
    }
    @Test void httpSuccessAndFailedResultAuditLeaveCommittedClaimForRecovery() {
        terminalFailure();
        jdbc.execute("ALTER TABLE audit_log ADD CONSTRAINT test_notification_audit_failure CHECK(event_type <> 'NOTIFICATION_MANUAL_FINISHED')");
        when(client.send(anyString())).thenReturn(SlackDeliveryResult.sent());
        assertThatThrownBy(() -> dispatcher.dispatchManually(request())).isInstanceOf(IllegalStateException.class);
        assertThat(status()).isEqualTo("PROCESSING");
        assertThat(jdbc.queryForObject("SELECT notification_manual_used FROM fraud_alert WHERE id=?", Boolean.class, id)).isTrue();
        expire(); states.recoverExpired();
        assertThat(status()).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT notification_next_retry_at IS NULL FROM fraud_alert WHERE id=?", Boolean.class, id)).isTrue();
        verify(client, times(1)).send(anyString());
    }
    @Test void manualSuccessIsAuditedAndCannotBeRepeated() {
        terminalFailure(); when(client.send(anyString())).thenReturn(SlackDeliveryResult.sent());
        assertThat(dispatcher.dispatchManually(request())).isTrue();
        assertThat(status()).isEqualTo("SENT");
        assertThat(dispatcher.dispatchManually(request())).isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE event_type LIKE 'NOTIFICATION_MANUAL_%' AND error_message LIKE ?", Integer.class, "alertId=" + id + ";%")).isEqualTo(2);
    }
    @Test void schemaRejectsProcessingWithoutLeaseAndManualRetry() {
        assertThatThrownBy(() -> jdbc.update("UPDATE fraud_alert SET notification_status='PROCESSING' WHERE id=?", id)).isInstanceOf(RuntimeException.class);
        terminalFailure(); states.beginManual(request()).orElseThrow();
        assertThatThrownBy(() -> jdbc.update("UPDATE fraud_alert SET notification_status='FAILED',notification_failure_code='OUTCOME_UNKNOWN',notification_next_retry_at=clock_timestamp()+interval '1 minute' WHERE id=?", id)).isInstanceOf(RuntimeException.class);
    }
    @Test void v5UpgradePreservesPendingSentFailedAndEvidence() {
        String schema = "notification_upgrade_test";
        org.flywaydb.core.Flyway.configure().dataSource(jdbc.getDataSource()).schemas(schema)
                .defaultSchema(schema).target("5").load().migrate();
        jdbc.update("INSERT INTO notification_upgrade_test.account(id,account_number,balance) VALUES (1,'s',10),(2,'t',0)");
        jdbc.update("""
                INSERT INTO notification_upgrade_test.account_transfer
                (id,request_id,source_account_id,target_account_id,amount,status,fds_status)
                VALUES (1,?,1,2,1,'COMPLETED','PENDING')
                """, UUID.randomUUID());
        for (String status : List.of("PENDING", "SENT", "FAILED")) {
            jdbc.update("""
                    INSERT INTO notification_upgrade_test.fraud_alert
                    (transfer_id,account_id,rule_code,risk_score,evidence,status,notification_status)
                    VALUES (1,1,?,40,'{"preserved":true}','OPEN',?)
                    """, status, status);
        }
        org.flywaydb.core.Flyway.configure().dataSource(jdbc.getDataSource()).schemas(schema)
                .defaultSchema(schema).load().migrate();
        var rows = jdbc.queryForList("SELECT * FROM notification_upgrade_test.fraud_alert ORDER BY id");
        assertThat(rows).hasSize(3);
        assertThat(rows.stream().map(row -> row.get("notification_status"))).containsExactly("PENDING", "SENT", "FAILED");
        for (var row : rows) {
            assertThat(row).containsEntry("notification_attempt_count", 0).containsEntry("notification_sent_at", null)
                    .containsEntry("notification_manual_used", false).containsEntry("notification_next_retry_at", null);
            assertThat(row.get("evidence").toString()).contains("\"preserved\": true");
        }
    }
    @Test void dueRetryCandidateUsesDatabaseTimeAndBudget() {
        var policy = NotificationStateServiceTest.policy(true);
        var candidates = new NotificationCandidates(jdbc, policy);
        assertThat(candidates.find()).contains(id);
        var attempt = states.begin(id).orElseThrow();
        states.finish(attempt, SlackDeliveryResult.failed(REMOTE_SERVER_ERROR, false));
        assertThat(candidates.find()).doesNotContain(id);
        jdbc.update("UPDATE fraud_alert SET notification_started_at=clock_timestamp()-interval '2 minutes',notification_lease_until=clock_timestamp()-interval '1 minute',notification_next_retry_at=clock_timestamp()-interval '1 second' WHERE id=?", id);
        assertThat(candidates.find()).contains(id);
        jdbc.update("UPDATE fraud_alert SET notification_attempt_count=3 WHERE id=?", id);
        assertThat(candidates.find()).doesNotContain(id);
    }
}
