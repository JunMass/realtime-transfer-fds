package com.example.realtime.transfer.service;

import com.example.realtime.account.domain.Account;
import com.example.realtime.transfer.domain.AccountTransfer;
import com.example.realtime.transfer.exception.InvalidTransferStateException;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CompletedTransferLookupTest {
    private final AccountTransferRepository repository = mock(AccountTransferRepository.class);
    private final CompletedTransferLookup lookup = new CompletedTransferLookup(repository);
    private final TransferCommand command = new TransferCommand(UUID.randomUUID(), 1L, 2L, new BigDecimal("10.0"));

    private AccountTransfer transfer() {
        var source = mock(Account.class);
        var target = mock(Account.class);
        when(source.getId()).thenReturn(1L);
        when(target.getId()).thenReturn(2L);
        var transfer = AccountTransfer.request(command.requestId(), source, target, new BigDecimal("10.00"));
        when(repository.findByRequestId(command.requestId())).thenReturn(Optional.of(transfer));
        return transfer;
    }

    @Test void matchesCompletedPayloadIgnoringDecimalScale() {
        transfer().complete(java.time.Instant.EPOCH);
        assertThat(lookup.find(command)).isEqualTo(CompletedTransferLookup.Result.MATCH);
    }

    @Test void changedAccountOrAmountIsConflict() {
        transfer().complete(java.time.Instant.EPOCH);
        assertThat(lookup.find(new TransferCommand(command.requestId(), 3L, 2L, command.amount())))
                .isEqualTo(CompletedTransferLookup.Result.CONFLICT);
        assertThat(lookup.find(new TransferCommand(command.requestId(), 1L, 3L, command.amount())))
                .isEqualTo(CompletedTransferLookup.Result.CONFLICT);
        assertThat(lookup.find(new TransferCommand(command.requestId(), 1L, 2L, new BigDecimal("11.00"))))
                .isEqualTo(CompletedTransferLookup.Result.CONFLICT);
    }

    @Test void unexpectedStateStopsEvenWithDifferentPayload() {
        transfer(); // REQUESTED is not evidence of a completed duplicate.
        assertThatThrownBy(() -> lookup.find(new TransferCommand(command.requestId(), 3L, 2L, command.amount())))
                .isInstanceOf(InvalidTransferStateException.class);
    }

    @Test void absentTransferIsNotReportedAsSuccessfulDuplicate() {
        when(repository.findByRequestId(command.requestId())).thenReturn(Optional.empty());
        assertThat(lookup.find(command)).isEqualTo(CompletedTransferLookup.Result.ABSENT);
    }
}
