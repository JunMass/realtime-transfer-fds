package com.example.realtime.fraud.repository;

import com.example.realtime.fraud.domain.FraudAlert;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface FraudAlertRepository extends JpaRepository<FraudAlert, Long> {

    Optional<FraudAlert> findByTransfer_IdAndRuleCode(Long transferId, String ruleCode);

    boolean existsByTransfer_IdAndRuleCode(Long transferId, String ruleCode);
}
