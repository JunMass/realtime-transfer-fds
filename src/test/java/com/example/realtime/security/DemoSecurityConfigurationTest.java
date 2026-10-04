package com.example.realtime.security;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.oauth2.server.resource.introspection.OpaqueTokenIntrospector;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import static org.assertj.core.api.Assertions.assertThat;
import static com.example.realtime.security.DemoTokenIntrospectorTest.*;

class DemoSecurityConfigurationTest {
    private final WebApplicationContextRunner web = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SecurityAutoConfiguration.class, UserDetailsServiceAutoConfiguration.class))
            .withUserConfiguration(DemoSecurityConfiguration.class, MvcConfiguration.class);

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    static class MvcConfiguration { }

    @Test void webStartupFailsClosedWithoutCredentials() {
        web.run(context -> assertThat(context).hasFailed());
    }

    @Test void webStartupFailsWithOneCredentialOrMalformedValue() {
        web.withPropertyValues("app.security.reader-token-sha256=" + hash(READER))
                .run(context -> assertThat(context).hasFailed());
        web.withPropertyValues("app.security.reader-token-sha256=invalid-secret",
                        "app.security.operator-token-sha256=" + hash(OPERATOR))
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasStackTraceContaining("digests are required");
                    assertThat(context.getStartupFailure().toString()).doesNotContain("invalid-secret");
                });
    }

    @Test void credentialsDoNotCreateFallbackPasswordLogin() {
        web.withPropertyValues("app.security.reader-token-sha256=" + hash(READER),
                        "app.security.operator-token-sha256=" + hash(OPERATOR))
                .run(context -> assertThat(context).hasNotFailed().hasSingleBean(OpaqueTokenIntrospector.class)
                        .doesNotHaveBean(UserDetailsService.class));
    }

    @Test void nonWebContextDoesNotRequireOrCreateWebSecurity() {
        new ApplicationContextRunner().withUserConfiguration(DemoSecurityConfiguration.class)
                .run(context -> assertThat(context).hasNotFailed()
                        .doesNotHaveBean(OpaqueTokenIntrospector.class)
                        .doesNotHaveBean(DemoSecurityConfiguration.class));
    }
}
