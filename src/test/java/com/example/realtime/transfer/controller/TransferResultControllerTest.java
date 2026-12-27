package com.example.realtime.transfer.controller;

import com.example.realtime.transfer.domain.FdsStatus;
import com.example.realtime.transfer.dto.TransferResultResponse;
import com.example.realtime.transfer.exception.TransferResultException;
import com.example.realtime.transfer.service.TransferResultService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.CannotCreateTransactionException;
import java.util.UUID;
import static com.example.realtime.transfer.dto.TransferResultResponse.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;

@WebMvcTest(TransferResultController.class)
@com.example.realtime.security.OperatorApiTest
class TransferResultControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean TransferResultService results;
    final UUID id = UUID.randomUUID();

    @Test void completedResponseIsMinimalAndNotCached() throws Exception {
        when(results.find(id)).thenReturn(new TransferResultResponse(id, 1L, ResultStatus.COMPLETED,
                new FdsResult(FdsStatus.PENDING, null, 0, null), 0L, null));
        mvc.perform(get("/api/transfers/requests/{id}", id)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.requestId").value(id.toString()))
                .andExpect(jsonPath("$.transferStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.fds.status").value("PENDING"))
                .andExpect(jsonPath("$.fds.failureCode").value(nullValue()))
                .andExpect(jsonPath("$.fds.nextRetryAt").value(nullValue()))
                .andExpect(jsonPath("$.alertCount").value(0))
                .andExpect(jsonPath("$.messageFailure").value(nullValue()))
                .andExpect(jsonPath("$.accountNumber").doesNotExist())
                .andExpect(jsonPath("$.evidence").doesNotExist());
    }

    @Test void unknownResponsePreservesNulls() throws Exception {
        when(results.find(id)).thenReturn(new TransferResultResponse(id, null, ResultStatus.UNKNOWN,
                null, null, new MessageFailure("MESSAGE", "REQUEST_CONFLICT")));
        mvc.perform(get("/api/transfers/requests/{id}", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.transferStatus").value("UNKNOWN"))
                .andExpect(jsonPath("$.transferId").value(nullValue()))
                .andExpect(jsonPath("$.fds").value(nullValue()))
                .andExpect(jsonPath("$.alertCount").value(nullValue()))
                .andExpect(jsonPath("$.messageFailure.scope").value("MESSAGE"));
    }

    @ParameterizedTest @ValueSource(strings = {"not-a-uuid", "1-2-3-4-5", "AAAAAAAAAAAAAAAAAAAAAA"})
    void invalidUuidDoesNotQuery(String input) throws Exception {
        mvc.perform(get("/api/transfers/requests/{id}", input)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(results);
    }

    @Test void missingResultIs404NotAnAssertionOfTransferFailure() throws Exception {
        when(results.find(id)).thenThrow(new TransferResultException(TransferResultException.Kind.NOT_AVAILABLE));
        mvc.perform(get("/api/transfers/requests/{id}", id)).andExpect(status().isNotFound())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("TRANSFER_RESULT_NOT_AVAILABLE"));
    }

    @ParameterizedTest @ValueSource(ints = {0, 1, 2})
    void unavailableIncludesTransactionBoundaryFailuresWithoutLeakingDetails(int type) throws Exception {
        RuntimeException failure = switch (type) {
            case 0 -> new DataAccessResourceFailureException("secret credentials");
            case 1 -> new CannotCreateTransactionException("secret credentials");
            default -> new TransferResultException(TransferResultException.Kind.UNAVAILABLE);
        };
        when(results.find(id)).thenThrow(failure);
        mvc.perform(get("/api/transfers/requests/{id}", id)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("TRANSFER_RESULT_UNAVAILABLE"))
                .andExpect(content().string(not(containsString("secret"))));
    }
}
