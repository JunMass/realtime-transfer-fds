package com.example.realtime.fraud.repository;

import com.example.realtime.fraud.domain.FraudAlert;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface FraudAlertRepository extends JpaRepository<FraudAlert, Long> {

    @Query(value = "SELECT * FROM fraud_alert WHERE id = :id FOR UPDATE SKIP LOCKED", nativeQuery = true)
    Optional<FraudAlert> findForNotificationClaim(@Param("id") long id);

    @Query(value = "SELECT * FROM fraud_alert WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<FraudAlert> findForNotificationResult(@Param("id") long id);

    long countByTransfer_Id(Long transferId);

    Optional<FraudAlert> findByTransfer_IdAndRuleCode(Long transferId, String ruleCode);

    boolean existsByTransfer_IdAndRuleCode(Long transferId, String ruleCode);

    @Modifying
    @Query(value = """
            INSERT INTO fraud_alert (transfer_id, account_id, rule_code, risk_score,
                                     evidence, status, notification_status)
            VALUES (:transferId, :accountId, :ruleCode, :riskScore,
                    CAST(:evidence AS jsonb), 'OPEN', 'PENDING')
            ON CONFLICT ON CONSTRAINT uk_fraud_alert_transfer_rule DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("transferId") long transferId, @Param("accountId") long accountId,
                       @Param("ruleCode") String ruleCode, @Param("riskScore") int riskScore,
                       @Param("evidence") String evidence);
}
