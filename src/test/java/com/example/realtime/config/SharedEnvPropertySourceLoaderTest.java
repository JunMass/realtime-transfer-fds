package com.example.realtime.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ByteArrayResource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SharedEnvPropertySourceLoaderTest {

    @TempDir
    Path directory;

    @Test
    void loadsActualFileThroughSpringConfigData() throws Exception {
        Path env = directory.resolve(".env");
        try (var input = getClass().getResourceAsStream("/config/shared.env")) {
            Files.copy(java.util.Objects.requireNonNull(input), env);
        }
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withPropertyValues("spring.profiles.active=local",
                        "spring.config.location=classpath:/application.yml,classpath:/application-local.yml,"
                                + env.toUri() + "[.sharedenv]")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    var environment = context.getEnvironment();
                    assertThat(environment.getProperty("spring.datasource.url"))
                            .isEqualTo("jdbc:postgresql://localhost:25432/file_database");
                    assertThat(environment.getProperty("spring.datasource.username")).isEqualTo("file_user");
                    assertThat(environment.getProperty("spring.datasource.password")).isEqualTo("test_@%+!=:,-.?");
                    assertThat(environment.getProperty("spring.kafka.bootstrap-servers")).isEqualTo("localhost:29092");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"KEY=\"secret\"", "KEY='secret'", "KEY=secret # comment", "KEY=${OTHER}",
            "KEY=secret\\n", "KEY =secret", "export KEY=secret", "KEY=secret\nKEY=other", "KEY=비밀"})
    void rejectsAmbiguousSyntaxWithoutLeakingValues(String contents) {
        assertThatThrownBy(() -> new SharedEnvPropertySourceLoader().load("test",
                new ByteArrayResource(contents.getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(java.io.IOException.class)
                .hasMessageContaining("line")
                .hasMessageNotContaining("secret")
                .hasMessageNotContaining("비밀");
    }
}
