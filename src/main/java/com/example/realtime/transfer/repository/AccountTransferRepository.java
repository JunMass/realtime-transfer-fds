package com.example.realtime.transfer.repository;

import com.example.realtime.transfer.domain.AccountTransfer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.UUID;

public interface AccountTransferRepository extends JpaRepository<AccountTransfer, Long> {

    Optional<AccountTransfer> findByRequestId(UUID requestId);

    boolean existsByRequestId(UUID requestId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from AccountTransfer t where t.id = :id")
    Optional<AccountTransfer> findForFdsUpdate(@Param("id") long id);

    // Missing and currently locked rows are both skipped by recovery, not declared failed.
    @Query(value = "select * from account_transfer where id = :id for update skip locked", nativeQuery = true)
    Optional<AccountTransfer> findForFdsRecovery(@Param("id") long id);
}
