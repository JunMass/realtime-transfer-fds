package com.example.realtime.account.controller;

import com.example.realtime.account.dto.AccountResponse;
import com.example.realtime.account.dto.CreateAccountRequest;
import com.example.realtime.account.exception.AccountNotFoundException;
import com.example.realtime.account.exception.DuplicateAccountNumberException;
import com.example.realtime.account.service.AccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AccountController.class)
@com.example.realtime.security.OperatorApiTest
class AccountControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccountService accountService;

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "{\"accountNumber\":123,\"initialBalance\":10}",
            "{\"accountNumber\":\"123\",\"initialBalance\":\"10\"}"})
    void rejectsCoercedTypes(String json) throws Exception {
        mockMvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        org.mockito.Mockito.verifyNoInteractions(accountService);
    }

    @Test
    void createsAccount() throws Exception {
        AccountResponse response = accountResponse();
        when(accountService.createAccount(any(CreateAccountRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountNumber": "110-123-456789",
                                  "initialBalance": 100000.00
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/accounts/1"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.accountNumber").value("110-123-456789"))
                .andExpect(jsonPath("$.balance").value(100000.00))
                .andExpect(jsonPath("$.createdAt").value("2026-08-18T10:00:00Z"))
                .andExpect(jsonPath("$.updatedAt").value("2026-08-18T10:00:00Z"));
    }

    @Test
    void rejectsBlankAccountNumber() throws Exception {
        mockMvc.perform(post("/api/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountNumber": "   ",
                                  "initialBalance": 0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("요청 값이 올바르지 않습니다."))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("accountNumber"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("계좌번호는 필수입니다."));
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        mockMvc.perform(post("/api/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ invalid json }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.fieldErrors").doesNotExist());
    }

    @Test
    void returnsConflictForDuplicateAccountNumber() throws Exception {
        when(accountService.createAccount(any(CreateAccountRequest.class)))
                .thenThrow(new DuplicateAccountNumberException());

        mockMvc.perform(post("/api/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountNumber": "110-123-456789",
                                  "initialBalance": 100000.00
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_ACCOUNT_NUMBER"))
                .andExpect(jsonPath("$.message").value("이미 존재하는 계좌번호입니다."))
                .andExpect(jsonPath("$.fieldErrors").doesNotExist());
    }

    @Test
    void getsAccount() throws Exception {
        when(accountService.getAccount(1L)).thenReturn(accountResponse());

        mockMvc.perform(get("/api/accounts/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.accountNumber").value("110-123-456789"))
                .andExpect(jsonPath("$.balance").value(100000.00));
    }

    @Test
    void returnsNotFoundForMissingAccount() throws Exception {
        when(accountService.getAccount(1L)).thenThrow(new AccountNotFoundException());

        mockMvc.perform(get("/api/accounts/1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("계좌를 찾을 수 없습니다."))
                .andExpect(jsonPath("$.fieldErrors").doesNotExist());
    }

    @Test
    void rejectsNonPositiveAccountId() throws Exception {
        mockMvc.perform(get("/api/accounts/0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("accountId"))
                .andExpect(jsonPath("$.fieldErrors[0].message")
                        .value("계좌 ID는 1 이상의 정수여야 합니다."));
    }

    @Test
    void rejectsNonNumericAccountId() throws Exception {
        mockMvc.perform(get("/api/accounts/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.fieldErrors").doesNotExist());
    }

    @Test
    @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
    void hidesUnexpectedExceptionDetails(org.springframework.boot.test.system.CapturedOutput logs) throws Exception {
        when(accountService.getAccount(1L))
                .thenThrow(new IllegalStateException("sensitive internal detail"));

        mockMvc.perform(get("/api/accounts/1"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.message").value("서버 내부 오류가 발생했습니다."))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("sensitive internal detail")
                )));
        org.assertj.core.api.Assertions.assertThat(logs.getAll()).doesNotContain("sensitive internal detail");
    }

    private AccountResponse accountResponse() {
        Instant timestamp = Instant.parse("2026-08-18T10:00:00Z");
        return new AccountResponse(
                1L,
                "110-123-456789",
                new BigDecimal("100000.00"),
                timestamp,
                timestamp
        );
    }
}
