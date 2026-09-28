package com.example.realtime.transfer.dto;

import com.example.realtime.transfer.domain.FdsStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record TransferResultResponse(UUID requestId, Long transferId, ResultStatus transferStatus,
                                     FdsResult fds, Long alertCount, MessageFailure messageFailure) {
    public enum ResultStatus { COMPLETED, UNKNOWN }
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record FdsResult(FdsStatus status, String failureCode, int attemptCount, Instant nextRetryAt) { }
    public record MessageFailure(String scope, String code) { }
}
