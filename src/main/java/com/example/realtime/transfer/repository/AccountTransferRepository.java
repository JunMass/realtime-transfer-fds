package com.example.realtime.transfer.repository;

import com.example.realtime.transfer.domain.AccountTransfer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

public interface AccountTransferRepository extends JpaRepository<AccountTransfer, Long> {

    // PostgreSQL evaluates the volatile timestamp once. Consume the returned row as a result set.
    @Transactional(propagation = Propagation.MANDATORY)
    @Query(value = """
            INSERT INTO account_transfer
                (request_id, source_account_id, target_account_id, amount, status, fds_status,
                 created_at, completed_at, updated_at)
            SELECT :requestId, :sourceId, :targetId, :amount, 'COMPLETED', 'PENDING', ts, ts, ts
            FROM (SELECT clock_timestamp() AS ts) AS completion
            RETURNING *
            """, nativeQuery = true)
    AccountTransfer insertCompleted(@Param("requestId") UUID requestId,
                                    @Param("sourceId") long sourceId,
                                    @Param("targetId") long targetId,
                                    @Param("amount") BigDecimal amount);

    Optional<AccountTransfer> findByRequestId(UUID requestId);

    boolean existsByRequestId(UUID requestId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from AccountTransfer t where t.id = :id")
    Optional<AccountTransfer> findForFdsUpdate(@Param("id") long id);

    // Missing and currently locked rows are both skipped by recovery, not declared failed.
    @Query(value = "select * from account_transfer where id = :id for update skip locked", nativeQuery = true)
    Optional<AccountTransfer> findForFdsRecovery(@Param("id") long id);
}
