package com.example.realtime.security;

import com.example.realtime.account.controller.AccountController;
import com.example.realtime.account.dto.AccountResponse;
import com.example.realtime.account.service.AccountService;
import com.example.realtime.common.web.GlobalExceptionHandler;
import com.example.realtime.transfer.controller.TransferController;
import com.example.realtime.transfer.controller.TransferResultController;
import com.example.realtime.transfer.domain.FdsStatus;
import com.example.realtime.transfer.dto.TransferAcceptedResponse;
import com.example.realtime.transfer.dto.TransferResultResponse;
import com.example.realtime.transfer.service.TransferRequestService;
import com.example.realtime.transfer.service.TransferResultService;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.error.BasicErrorController;
import org.springframework.boot.webmvc.autoconfigure.error.ErrorMvcAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.assertj.AssertableWebApplicationContext;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.ResolvableType;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.View;
import org.springframework.web.servlet.ViewResolver;
import org.springframework.web.servlet.handler.SimpleUrlHandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;
import org.springframework.web.servlet.view.ContentNegotiatingViewResolver;
import org.springframework.web.servlet.view.UrlBasedViewResolver;
import org.springframework.web.servlet.view.ViewResolverComposite;
import org.springframework.web.servlet.view.xslt.XsltView;
import org.springframework.web.servlet.view.xslt.XsltViewResolver;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.example.realtime.security.DemoTokenIntrospectorTest.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Targeted Boot MVC wiring, not a deployed-app/VEX proof. No server, DB or broker. */
class MvcSecuritySurfaceTest {
    private static final UUID ID = UUID.fromString("6a8f4bd1-4c37-4b45-87fd-0de43e0bc190");
    private static final Set<Class<?>> CONTROLLERS = Set.of(
            AccountController.class, TransferController.class, TransferResultController.class);
    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PropertyPlaceholderAutoConfiguration.class,
                    JacksonAutoConfiguration.class, HttpMessageConvertersAutoConfiguration.class,
                    ValidationAutoConfiguration.class, DispatcherServletAutoConfiguration.class,
                    WebMvcAutoConfiguration.class, ErrorMvcAutoConfiguration.class, SecurityAutoConfiguration.class))
            .withUserConfiguration(BusinessApi.class)
            .withPropertyValues("app.security.reader-token-sha256=" + hash(READER),
                    "app.security.operator-token-sha256=" + hash(OPERATOR));

    @Test
    void jackson3OwnsApplicationJsonWhileHibernateJackson2RemainsRuntimeOnly() {
        runner.run(context -> {
            assertThat(context).hasNotFailed()
                    .hasSingleBean(tools.jackson.databind.json.JsonMapper.class);
            assertThat(context.getBeanNamesForType(
                    Class.forName("com.fasterxml.jackson.databind.ObjectMapper"))).isEmpty();
            var adapter = context.getBean(
                    org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter.class);
            assertThat(adapter.getMessageConverters()).anyMatch(converter -> converter instanceof
                    org.springframework.http.converter.json.JacksonJsonHttpMessageConverter);
        });
    }

    @Test
    void realMvcAndErrorViewsArePresentButDoNotUseXslt() {
        runner.run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(WebMvcAutoConfiguration.class)
                    .hasSingleBean(BasicErrorController.class).hasSingleBean(DispatcherServlet.class);
            assertThat(context.getBeansOfType(View.class)).isNotEmpty();
            context.getBeansOfType(View.class).values().forEach(MvcSecuritySurfaceTest::assertNotXslt);
            assertThat(context.getBeansOfType(ViewResolver.class)).isNotEmpty();
            context.getBeansOfType(ViewResolver.class).values().forEach(MvcSecuritySurfaceTest::assertResolver);
        });
    }

    @Test
    void allFourBusinessMappingsReturnDtoBodiesAndCatchAllIsOnlyStaticResources() {
        runner.run(context -> {
            var mapping = context.getBean(RequestMappingHandlerMapping.class);
            var handlers = mapping.getHandlerMethods().values().stream()
                    .filter(handler -> CONTROLLERS.contains(handler.getBeanType())).toList();
            assertThat(handlers).hasSize(4);
            for (var handler : handlers) {
                assertThat(handler.getBeanType()).hasAnnotation(RestController.class);
                assertThat(handler.getMethod().getReturnType()).isEqualTo(ResponseEntity.class);
                assertThat(ResolvableType.forMethodReturnType(handler.getMethod()).resolveGeneric(0))
                        .isIn(AccountResponse.class, TransferAcceptedResponse.class, TransferResultResponse.class);
            }
            assertThat(mapping.getHandlerMethods().keySet()).allSatisfy(info ->
                    assertThat(info.getPatternValues()).noneMatch(pattern -> pattern.contains("**")));
            var catchAll = context.getBeansOfType(SimpleUrlHandlerMapping.class).values().stream()
                    .flatMap(handlerMapping -> handlerMapping.getHandlerMap().entrySet().stream())
                    .filter(entry -> entry.getKey().contains("**")).toList();
            assertThat(catchAll).isNotEmpty();
            catchAll.forEach(entry -> assertThat(entry.getValue()).isInstanceOf(ResourceHttpRequestHandler.class));
        });
    }

    @Test
    void allBusinessEndpointsReturnJsonWithoutViewsOrAsyncStreams() {
        runner.run(context -> {
            stubServices(context);
            var mvc = mockMvc(context);
            int[] expectedStatuses = {200, 201, 202, 200};
            var requests = businessRequests(MediaType.APPLICATION_JSON);
            for (int index = 0; index < requests.size(); index++) {
                mvc.perform(requests.get(index)).andExpect(status().is(expectedStatuses[index]))
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                        .andExpect(MvcSecuritySurfaceTest::assertBodyOnly);
            }
        });
    }

    @Test
    void htmlAndEventStreamRequestsCannotTurnBusinessDtosIntoViewsOrSseFragments() {
        runner.run(context -> {
            stubServices(context);
            var mvc = mockMvc(context);
            for (var accept : List.of(MediaType.TEXT_HTML, MediaType.TEXT_EVENT_STREAM)) {
                for (var request : businessRequests(accept)) {
                    mvc.perform(request).andExpect(status().isNotAcceptable())
                            .andExpect(MvcSecuritySurfaceTest::assertBodyOnly);
                }
            }
        });
    }

    @Test
    void unlistedRoutesAndDirectErrorRequestsAreStillDenied() {
        runner.run(context -> {
            var mvc = mockMvc(context);
            mvc.perform(get("/error").accept(MediaType.TEXT_HTML)).andExpect(status().isUnauthorized());
            for (String path : List.of("/error", "/unknown", "/unregistered.xsl")) {
                mvc.perform(get(path).header("Authorization", "Bearer " + OPERATOR).accept(MediaType.TEXT_HTML))
                        .andExpect(status().isForbidden()).andExpect(MvcSecuritySurfaceTest::assertBodyOnly);
            }
            verifyNoInteractions(context.getBean(AccountService.class), context.getBean(TransferRequestService.class),
                    context.getBean(TransferResultService.class));
        });
    }

    @Test
    void simulatedInternalHtmlErrorUsesTheExplicitDefaultErrorView() {
        runner.run(context -> mockMvc(context).perform(get("/error").accept(MediaType.TEXT_HTML)
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/missing")
                        .with(request -> { request.setDispatcherType(DispatcherType.ERROR); return request; }))
                .andExpect(status().isNotFound()).andExpect(handler().handlerType(BasicErrorController.class))
                .andExpect(view().name("error")).andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(result -> assertThat(result.getRequest().isAsyncStarted()).isFalse()));
    }

    private static void assertNotXslt(View view) {
        assertThat(view).isNotInstanceOf(XsltView.class);
    }

    private static void assertResolver(ViewResolver resolver) {
        assertThat(resolver).isNotInstanceOf(XsltViewResolver.class);
        if (resolver instanceof UrlBasedViewResolver) {
            var viewClass = (Class<?>) ReflectionTestUtils.getField(resolver, "viewClass");
            assertThat(viewClass).isNotNull();
            assertThat(XsltView.class.isAssignableFrom(viewClass)).isFalse();
        }
        if (resolver instanceof ContentNegotiatingViewResolver negotiating) {
            if (negotiating.getViewResolvers() != null) negotiating.getViewResolvers().forEach(MvcSecuritySurfaceTest::assertResolver);
            if (negotiating.getDefaultViews() != null) negotiating.getDefaultViews().forEach(MvcSecuritySurfaceTest::assertNotXslt);
        }
        if (resolver instanceof ViewResolverComposite composite) {
            composite.getViewResolvers().forEach(MvcSecuritySurfaceTest::assertResolver);
        }
    }

    private static void assertBodyOnly(MvcResult result) {
        assertThat(result.getModelAndView()).isNull();
        assertThat(result.getRequest().isAsyncStarted()).isFalse();
        assertThat(result.getResponse().getContentType()).isNotEqualTo(MediaType.TEXT_EVENT_STREAM_VALUE);
    }

    private static MockMvc mockMvc(AssertableWebApplicationContext context) {
        assertThat(context).hasNotFailed();
        return MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext()).apply(springSecurity()).build();
    }

    private static void stubServices(AssertableWebApplicationContext context) {
        var account = new AccountResponse(1L, "mvc-demo", BigDecimal.TEN, Instant.EPOCH, Instant.EPOCH);
        when(context.getBean(AccountService.class).getAccount(1L)).thenReturn(account);
        when(context.getBean(AccountService.class).createAccount(any())).thenReturn(account);
        when(context.getBean(TransferRequestService.class).requestTransfer(any())).thenReturn(new TransferAcceptedResponse(ID));
        when(context.getBean(TransferResultService.class).find(ID)).thenReturn(new TransferResultResponse(ID, 1L,
                TransferResultResponse.ResultStatus.COMPLETED,
                new TransferResultResponse.FdsResult(FdsStatus.COMPLETED, null, 1, null), 0L, null));
    }

    private static List<MockHttpServletRequestBuilder> businessRequests(MediaType accept) {
        var requests = List.of(get("/api/accounts/1"), post("/api/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountNumber\":\"mvc-demo\",\"initialBalance\":100}"),
                post("/api/transfers").contentType(MediaType.APPLICATION_JSON).content("""
                        {"requestId":"6a8f4bd1-4c37-4b45-87fd-0de43e0bc190",
                         "sourceAccountId":1,"targetAccountId":2,"amount":10}
                        """), get("/api/transfers/requests/" + ID));
        requests.forEach(request -> request.accept(accept).header("Authorization", "Bearer " + OPERATOR));
        return requests;
    }

    @TestConfiguration(proxyBeanMethods = false)
    @Import({AccountController.class, TransferController.class, TransferResultController.class,
            GlobalExceptionHandler.class, DemoSecurityConfiguration.class})
    static class BusinessApi {
        @Bean AccountService accounts() { return mock(AccountService.class); }
        @Bean TransferRequestService transfers() { return mock(TransferRequestService.class); }
        @Bean TransferResultService results() { return mock(TransferResultService.class); }
    }
}
