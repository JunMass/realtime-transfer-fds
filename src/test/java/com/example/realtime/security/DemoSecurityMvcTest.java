package com.example.realtime.security;

import com.example.realtime.account.controller.AccountController;
import com.example.realtime.account.dto.AccountResponse;
import com.example.realtime.account.service.AccountService;
import com.example.realtime.transfer.controller.TransferController;
import com.example.realtime.transfer.controller.TransferResultController;
import com.example.realtime.transfer.dto.TransferAcceptedResponse;
import com.example.realtime.transfer.dto.TransferResultResponse;
import com.example.realtime.transfer.service.TransferRequestService;
import com.example.realtime.transfer.service.TransferResultService;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static com.example.realtime.security.DemoTokenIntrospectorTest.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({AccountController.class, TransferController.class, TransferResultController.class})
@Import({DemoSecurityConfiguration.class, DemoSecurityMvcTest.ProbeStub.class})
class DemoSecurityMvcTest {
    @Autowired MockMvc mvc;

    @Test void demoShellAssetsArePublicButDoNotExpandApiOrMethodAccess() throws Exception {
        for (String path : new String[]{"/demo/index.html", "/demo/demo.css", "/demo/demo-core.js", "/demo/demo.js"}) {
            mvc.perform(get(path)).andExpect(status().isOk())
                    .andExpect(header().string("Content-Security-Policy", containsString("connect-src 'self'")))
                    .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")))
                    .andExpect(header().string("Referrer-Policy", "no-referrer"))
                    .andExpect(header().string("Cache-Control", containsString("no-store")));
            mvc.perform(post(path)).andExpect(status().isUnauthorized());
            mvc.perform(post(path).header("Authorization", bearer(OPERATOR))).andExpect(status().isForbidden());
        }
        mvc.perform(get("/demo/index.html")).andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("id=\"transfer-form\"")));
        for (String path : new String[]{"/demo/secret.txt", "/demo/demo.js/extra", "/demo/", "/"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", bearer(OPERATOR))).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/accounts/1")).andExpect(status().isUnauthorized());
        verifyNoInteractions(accounts, transfers, results);
    }
    @MockitoBean AccountService accounts;
    @MockitoBean TransferRequestService transfers;
    @MockitoBean TransferResultService results;
    private static final UUID ID = UUID.fromString("6a8f4bd1-4c37-4b45-87fd-0de43e0bc190");

    @DynamicPropertySource static void credentials(DynamicPropertyRegistry registry) {
        registry.add("app.security.reader-token-sha256", () -> hash(READER));
        registry.add("app.security.operator-token-sha256", () -> hash(OPERATOR));
    }

    // This slice verifies the filter's exact probe allowlist, not real Actuator health contributors.
    @RestController static class ProbeStub {
        @GetMapping({"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness", "/actuator/info",
                "/actuator/metrics/fds.transfer.request", "/actuator/metrics/fds.transfer.consume",
                "/actuator/metrics/fds.processing", "/actuator/metrics/fds.transfer.retry"})
        Map<String, String> probe() { return Map.of("status", "UP"); }
    }

    @Test void anonymousAndInvalidTokensCannotReachServices() throws Exception {
        for (String value : new String[]{"", "Bearer " + "x".repeat(64), "Bearer invalid token",
                "Basic dXNlcjpwYXNz", "Bearer "}) {
            mvc.perform(get("/api/accounts/1").header("Authorization", value))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string("WWW-Authenticate", "Bearer"))
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                    .andExpect(content().string(not(containsString("invalid token"))))
                    .andExpect(header().doesNotExist("Set-Cookie"));
        }
        mvc.perform(post("/api/transfers").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(accounts, transfers, results);
    }

    @Test void bothRolesCanReadBothBusinessEndpoints() throws Exception {
        when(accounts.getAccount(1L)).thenReturn(account());
        when(results.find(ID)).thenReturn(new TransferResultResponse(ID, null,
                TransferResultResponse.ResultStatus.UNKNOWN, null, null, null));
        for (String token : new String[]{READER, OPERATOR}) {
            mvc.perform(get("/api/accounts/1").header("Authorization", bearer(token))).andExpect(status().isOk());
            mvc.perform(get("/api/transfers/requests/" + ID).header("Authorization", bearer(token)))
                    .andExpect(status().isOk());
        }
        verify(accounts, times(2)).getAccount(1L);
        verify(results, times(2)).find(ID);
    }

    @Test void readerCannotWriteOrSpoofRole() throws Exception {
        for (String path : new String[]{"/api/accounts", "/api/transfers"}) {
            mvc.perform(post(path).header("Authorization", bearer(READER)).header("X-Role", "OPERATOR")
                            .param("role", "OPERATOR").contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
        verifyNoInteractions(accounts, transfers, results);
    }

    @Test void operatorCanWriteWithoutSessionOrCsrfCookie() throws Exception {
        when(accounts.createAccount(any())).thenReturn(account());
        when(transfers.requestTransfer(any())).thenReturn(new TransferAcceptedResponse(ID));
        var response = mvc.perform(post("/api/accounts").header("Authorization", bearer(OPERATOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountNumber\":\"demo-1\",\"initialBalance\":100}"))
                .andExpect(status().isCreated()).andExpect(header().doesNotExist("Set-Cookie")).andReturn();
        assertThat(response.getRequest().getSession(false)).isNull();
        mvc.perform(post("/api/transfers").header("Authorization", bearer(OPERATOR))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                        {"requestId":"6a8f4bd1-4c37-4b45-87fd-0de43e0bc190",
                         "sourceAccountId":1,"targetAccountId":2,"amount":10}
                        """))
                .andExpect(status().isAccepted());
        verify(accounts).createAccount(any());
        verify(transfers).requestTransfer(any());
        mvc.perform(get("/api/accounts/1")).andExpect(status().isUnauthorized());
    }

    @Test void credentialsOnlyWorkInAuthorizationHeader() throws Exception {
        mvc.perform(get("/api/accounts/1").param("access_token", OPERATOR)
                        .cookie(new Cookie("Authorization", OPERATOR)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/transfers").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("access_token", OPERATOR)).andExpect(status().isUnauthorized());
        verifyNoInteractions(accounts, transfers, results);
    }

    @Test void onlyExactGetHealthAndLivenessAreAnonymous() throws Exception {
        for (String path : new String[]{"/actuator/health", "/actuator/health/liveness"}) {
            mvc.perform(get(path)).andExpect(status().isOk());
            for (HttpMethod method : new HttpMethod[]{HttpMethod.POST, HttpMethod.HEAD, HttpMethod.OPTIONS}) {
                mvc.perform(request(method, path)).andExpect(status().isUnauthorized());
                mvc.perform(request(method, path).header("Authorization", bearer(OPERATOR)))
                        .andExpect(status().isForbidden());
            }
        }
        for (String path : new String[]{"/actuator/health/readiness", "/actuator/info"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            for (String token : new String[]{READER, OPERATOR}) {
                mvc.perform(get(path).header("Authorization", bearer(token))).andExpect(status().isOk());
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/env", "/actuator/health/db", "/actuator/health/liveness/extra",
            "/api/accounts/1/extra", "/api/transfers/requests/id/extra", "/api/unknown", "/error", "/login", "/logout"})
    void unlistedPathsAreDeniedEvenForOperator(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization", bearer(OPERATOR))).andExpect(status().isForbidden());
        verifyNoInteractions(accounts, transfers, results);
    }

    @Test void unlistedBusinessMethodsAreDenied() throws Exception {
        for (HttpMethod method : new HttpMethod[]{HttpMethod.PUT, HttpMethod.DELETE, HttpMethod.PATCH, HttpMethod.HEAD}) {
            mvc.perform(request(method, "/api/accounts/1").header("Authorization", bearer(OPERATOR)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/transfers").header("Authorization", bearer(OPERATOR))).andExpect(status().isForbidden());
        verifyNoInteractions(accounts, transfers, results);
    }

    @Test void crossOriginAndPreflightAreRejectedWithoutServiceCalls() throws Exception {
        mvc.perform(post("/api/transfers").header("Authorization", bearer(OPERATOR))
                        .header("Origin", "https://untrusted.example").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden()).andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        mvc.perform(options("/api/transfers").header("Origin", "https://untrusted.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(accounts, transfers, results);
    }

    @Test void internalErrorDispatchIsNotReplacedByAuthenticationError() throws Exception {
        mvc.perform(get("/error").with(request -> {
                    request.setDispatcherType(DispatcherType.ERROR);
                    return request;
                }))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
    }

    @Test void onlyFourMetricGetPathsAreAllowedForReaderAndOperator() throws Exception {
        for (String name : new String[]{"fds.transfer.request", "fds.transfer.consume", "fds.processing", "fds.transfer.retry"}) {
            String path = "/actuator/metrics/" + name;
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            for (String token : new String[]{READER, OPERATOR}) {
                mvc.perform(get(path).header("Authorization", bearer(token))).andExpect(status().isOk());
                mvc.perform(post(path).header("Authorization", bearer(token))).andExpect(status().isForbidden());
            }
        }
        for (String path : new String[]{"/actuator/metrics", "/actuator/metrics/jvm.memory.used",
                "/actuator/metrics/fds.processing/extra", "/actuator/prometheus"}) {
            mvc.perform(get(path).header("Authorization", bearer(OPERATOR))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(accounts, transfers, results);
    }

    private static String bearer(String token) { return "Bearer " + token; }
    private static AccountResponse account() {
        return new AccountResponse(1L, "demo-1", BigDecimal.TEN, Instant.EPOCH, Instant.EPOCH);
    }
}
