package com.example.realtime.transfer.controller;

import com.example.realtime.common.web.ErrorResponse;
import com.example.realtime.common.json.StrictJson;
import jakarta.validation.constraints.Pattern;
import org.springframework.validation.annotation.Validated;
import com.example.realtime.transfer.dto.TransferResultResponse;
import com.example.realtime.transfer.exception.TransferResultException;
import com.example.realtime.transfer.service.TransferResultService;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@Validated
@RestController
@RequestMapping("/api/transfers/requests")
public class TransferResultController {
    private final TransferResultService results;
    public TransferResultController(TransferResultService results) { this.results = results; }

    @GetMapping("/{requestId}")
    public ResponseEntity<TransferResultResponse> find(
            @PathVariable @Pattern(regexp = StrictJson.UUID_PATTERN,
                    message = "요청 ID는 표준 UUID 형식이어야 합니다.") String requestId) {
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(results.find(UUID.fromString(requestId)));
    }

    @ExceptionHandler(TransferResultException.class)
    public ResponseEntity<ErrorResponse> resultFailure(TransferResultException failure) {
        if (failure.kind() == TransferResultException.Kind.NOT_AVAILABLE) {
            return ResponseEntity.status(404).cacheControl(org.springframework.http.CacheControl.noStore())
                    .body(ErrorResponse.of("TRANSFER_RESULT_NOT_AVAILABLE", "이체 결과를 아직 확인할 수 없습니다."));
        }
        return unavailable(failure);
    }

    // Includes errors starting/ending the service transaction, outside the method body.
    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    public ResponseEntity<ErrorResponse> unavailable(RuntimeException failure) {
        LoggerFactory.getLogger(TransferResultController.class).warn("Transfer result unavailable; errorType={}",
                failure.getClass().getSimpleName());
        return ResponseEntity.status(503).cacheControl(org.springframework.http.CacheControl.noStore())
                .body(ErrorResponse.of("TRANSFER_RESULT_UNAVAILABLE", "이체 결과를 일시적으로 조회할 수 없습니다."));
    }
}
