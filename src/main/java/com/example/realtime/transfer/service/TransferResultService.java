package com.example.realtime.transfer.service;

import com.example.realtime.audit.repository.AuditLogRepository;
import com.example.realtime.fraud.repository.FraudAlertRepository;
import com.example.realtime.transfer.domain.FdsFailure;
import com.example.realtime.transfer.domain.TransferStatus;
import com.example.realtime.transfer.dto.TransferResultResponse;
import com.example.realtime.transfer.exception.TransferResultException;
import com.example.realtime.transfer.messaging.producer.TransferDltErrorCode;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.Arrays;
import java.util.UUID;
import static com.example.realtime.transfer.dto.TransferResultResponse.*;
import static com.example.realtime.transfer.exception.TransferResultException.Kind.*;

@Service
public class TransferResultService {
    private final AccountTransferRepository transfers;
    private final AuditLogRepository audits;
    private final FraudAlertRepository alerts;

    public TransferResultService(AccountTransferRepository transfers, AuditLogRepository audits, FraudAlertRepository alerts) {
        this.transfers = transfers;
        this.audits = audits;
        this.alerts = alerts;
    }

    // One PostgreSQL snapshot for transfer, FDS status and count; never joins a caller's write transaction.
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.REPEATABLE_READ, readOnly = true, timeout = 10)
    public TransferResultResponse find(UUID requestId) {
        var transfer = transfers.findByRequestId(requestId);
        if (transfer.isPresent()) {
            var t = transfer.get();
            if (t.getStatus() != TransferStatus.COMPLETED || t.getCompletedAt() == null || t.getFdsStatus() == null) {
                throw new TransferResultException(UNAVAILABLE);
            }
            String code = t.getFdsFailureReason();
            if (code != null && Arrays.stream(FdsFailure.values()).noneMatch(value -> value.name().equals(t.getFdsFailureReason()))) {
                code = "FDS_PROCESSING_FAILED";
            }
            return new TransferResultResponse(requestId, t.getId(), ResultStatus.COMPLETED,
                    new FdsResult(t.getFdsStatus(), code, t.getFdsAttemptCount(), t.getFdsNextRetryAt()),
                    alerts.countByTransfer_Id(t.getId()), null);
        }
        var failure = audits.findFirstByRequestIdAndEventTypeAndProcessingStatusOrderByCreatedAtDescIdDesc(
                requestId, "FINAL_FAILURE", "FAILED").orElseThrow(() -> new TransferResultException(NOT_AVAILABLE));
        String code = Arrays.stream(TransferDltErrorCode.values()).map(Enum::name)
                .filter(value -> value.equals(failure.getErrorCode())).findFirst().orElse("MESSAGE_PROCESSING_FAILED");
        return new TransferResultResponse(requestId, null, ResultStatus.UNKNOWN, null, null,
                new MessageFailure("MESSAGE", code));
    }
}
