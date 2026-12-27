package com.example.realtime.transfer.controller;

import com.example.realtime.transfer.dto.CreateTransferRequest;
import com.example.realtime.transfer.dto.TransferAcceptedResponse;
import com.example.realtime.transfer.messaging.exception.KafkaPublishException;
import com.example.realtime.transfer.service.TransferRequestService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TransferController.class)
@com.example.realtime.security.OperatorApiTest
class TransferControllerTest {

    private static final UUID REQUEST_ID =
            UUID.fromString("6a8f4bd1-4c37-4b45-87fd-0de43e0bc190");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TransferRequestService transferRequestService;

    @Test
    void acceptsTransferRequestAfterPublishing() throws Exception {
        when(transferRequestService.requestTransfer(any(CreateTransferRequest.class)))
                .thenReturn(new TransferAcceptedResponse(REQUEST_ID));

        mockMvc.perform(post("/api/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequestJson()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.requestId").value(REQUEST_ID.toString()));
    }

    @Test
    void rejectsMissingRequestId() throws Exception {
        mockMvc.perform(post("/api/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sourceAccountId": 1,
                                  "targetAccountId": 2,
                                  "amount": 50000.00
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("requestId"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("요청 ID는 필수입니다."));
        verifyNoInteractions(transferRequestService);
    }

    @Test
    void rejectsSameSourceAndTargetAccount() throws Exception {
        mockMvc.perform(post("/api/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "requestId": "6a8f4bd1-4c37-4b45-87fd-0de43e0bc190",
                                  "sourceAccountId": 1,
                                  "targetAccountId": 1,
                                  "amount": 50000.00
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("accountsDifferent"))
                .andExpect(jsonPath("$.fieldErrors[0].message")
                        .value("출금 계좌와 입금 계좌는 달라야 합니다."));
        verifyNoInteractions(transferRequestService);
    }

    @Test
    void rejectsStringMoneyAndNonCanonicalRequestIds() throws Exception {
        for (String json : new String[] {validRequestJson().replace("50000.00", "\"50000.00\""),
                validRequestJson().replace(REQUEST_ID.toString(), "1-2-3-4-5"),
                validRequestJson().replace(REQUEST_ID.toString(), "AAAAAAAAAAAAAAAAAAAAAA")}) {
            mockMvc.perform(post("/api/transfers").contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
        verifyNoInteractions(transferRequestService);
    }

    @Test
    @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
    void returnsServiceUnavailableWhenPublishingFails(org.springframework.boot.test.system.CapturedOutput logs) throws Exception {
        when(transferRequestService.requestTransfer(any(CreateTransferRequest.class)))
                .thenThrow(new KafkaPublishException(
                        new IllegalStateException("sensitive broker detail")
                ));

        mockMvc.perform(post("/api/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequestJson()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("TRANSFER_REQUEST_UNAVAILABLE"))
                .andExpect(jsonPath("$.message")
                        .value("이체 요청을 일시적으로 접수할 수 없습니다."))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("sensitive broker detail")
                )));
        org.assertj.core.api.Assertions.assertThat(logs.getAll()).doesNotContain("sensitive broker detail");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2.9", "2.0", "2e0", "\"2\"", "9223372036854775808"})
    void rejectsNonIntegerIdsBeforeCallingService(String id) throws Exception {
        for (String field : new String[]{"sourceAccountId", "targetAccountId"}) {
            // Keep the other ID different even if Jackson were to truncate the input to 2.
            String json = validRequestJson().replace("\"targetAccountId\": 2", "\"targetAccountId\": 9")
                    .replaceAll("\"" + field + "\": [19]", "\"" + field + "\": " + id);
            mockMvc.perform(post("/api/transfers").contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
        verifyNoInteractions(transferRequestService);
    }

    @Test
    void deniesUnlistedMethodBeforeController() throws Exception {
        mockMvc.perform(get("/api/transfers"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        verifyNoInteractions(transferRequestService);
    }

    @Test
    void preservesUnsupportedMediaType() throws Exception {
        mockMvc.perform(post("/api/transfers").contentType(MediaType.TEXT_PLAIN).content(validRequestJson()))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
        verifyNoInteractions(transferRequestService);
    }

    @Test
    void deniesUnlistedPathBeforeController() throws Exception {
        mockMvc.perform(get("/api/does-not-exist"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        verifyNoInteractions(transferRequestService);
    }

    private String validRequestJson() {
        return """
                {
                  "requestId": "6a8f4bd1-4c37-4b45-87fd-0de43e0bc190",
                  "sourceAccountId": 1,
                  "targetAccountId": 2,
                  "amount": 50000.00
                }
                """;
    }
}
