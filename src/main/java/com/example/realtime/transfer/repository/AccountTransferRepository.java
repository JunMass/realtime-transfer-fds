package com.example.realtime.transfer.repository;

import com.example.realtime.transfer.domain.AccountTransfer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AccountTransferRepository extends JpaRepository<AccountTransfer, Long> {

    Optional<AccountTransfer> findByRequestId(UUID requestId);

    boolean existsByRequestId(UUID requestId);
}
