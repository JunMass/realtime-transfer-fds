package com.example.realtime.security;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.introspection.OpaqueTokenIntrospector;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;

import java.io.IOException;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableWebSecurity
public class DemoSecurityConfiguration {
    @Bean
    OpaqueTokenIntrospector demoTokenIntrospector(Environment environment) {
        return new DemoTokenIntrospector(
                environment.getProperty("app.security.reader-token-sha256"),
                environment.getProperty("app.security.operator-token-sha256"));
    }

    @Bean
    SecurityFilterChain demoSecurityFilterChain(HttpSecurity http, OpaqueTokenIntrospector introspector)
            throws Exception {
        AuthenticationEntryPoint unauthorized = (request, response, exception) -> {
            response.setHeader("WWW-Authenticate", "Bearer");
            error(response, 401, "UNAUTHORIZED", "인증이 필요합니다.");
        };
        AccessDeniedHandler forbidden = (request, response, exception) ->
                error(response, 403, "FORBIDDEN", "접근 권한이 없습니다.");
        DefaultBearerTokenResolver resolver = new DefaultBearerTokenResolver();
        resolver.setAllowFormEncodedBodyParameter(false);
        resolver.setAllowUriQueryParameter(false);

        return http
                // Header-only bearer credentials: no browser-automatic cookie/Basic authentication.
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(request -> new CorsConfiguration()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .headers(headers -> headers.addHeaderWriter((request, response) -> {
                    if (request.getRequestURI().startsWith(request.getContextPath() + "/demo/")) {
                        response.setHeader("Content-Security-Policy", "default-src 'none'; script-src 'self'; "
                                + "style-src 'self'; connect-src 'self'; img-src 'self'; "
                                + "base-uri 'none'; form-action 'none'; frame-ancestors 'none'");
                        response.setHeader("Referrer-Policy", "no-referrer");
                    }
                }))
                .authorizeHttpRequests(auth -> auth
                        // Preserve errors from already authorized requests, not direct REQUEST /error access.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        // Only the empty demo shell is public; API authorization remains unchanged.
                        .requestMatchers(HttpMethod.GET, "/demo/index.html", "/demo/demo.css",
                                "/demo/demo-core.js", "/demo/demo.js").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/liveness").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/accounts/{accountId}",
                                "/api/transfers/requests/{requestId}",
                                "/actuator/health/readiness", "/actuator/info",
                                "/actuator/metrics/fds.transfer.request", "/actuator/metrics/fds.transfer.consume",
                                "/actuator/metrics/fds.processing", "/actuator/metrics/fds.transfer.retry")
                        .hasAnyRole("READER", "OPERATOR")
                        .requestMatchers(HttpMethod.POST, "/api/accounts", "/api/transfers").hasRole("OPERATOR")
                        .anyRequest().denyAll())
                .exceptionHandling(errors -> errors.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
                .oauth2ResourceServer(resource -> resource
                        .bearerTokenResolver(resolver)
                        .opaqueToken(opaque -> opaque.introspector(introspector))
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden))
                .build();
    }

    private static void error(HttpServletResponse response, int status, String code, String message)
            throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");
        response.setHeader("Cache-Control", "no-store");
        response.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}");
    }
}
