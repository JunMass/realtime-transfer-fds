package com.example.realtime.fraud.service;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.slf4j.LoggerFactory;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.fds.manual.enabled", havingValue = "true")
public class FdsManualConfiguration {
    @Bean
    ApplicationRunner fdsManualRunner(Environment env, FdsProcessingService processing,
                                     ConfigurableApplicationContext context) {
        validateMode(env);
        return args -> {
            try {
                var console = System.console();
                if (console == null) throw new SecurityException("Interactive console required");
                FdsManualAuthorization.verify(env.getProperty("FDS_MANUAL_TOKEN_SHA256"),
                        console.readPassword("Manual recovery secret: "));
                long id = Long.parseLong(env.getRequiredProperty("app.fds.manual.transfer-id"));
                if (id != Long.parseLong(env.getRequiredProperty("app.fds.manual.confirm-transfer-id"))) {
                    throw new IllegalArgumentException("Transfer confirmation mismatch");
                }
                var request = new FdsManualRequest(id, env.getRequiredProperty("app.fds.manual.operator-id"),
                        FdsManualRequest.Reason.valueOf(env.getRequiredProperty("app.fds.manual.reason")));
                boolean executed = processing.recoverManually(request);
                LoggerFactory.getLogger(FdsManualConfiguration.class).info(
                        "FDS manual command finished; transferId={}, executed={}; inspect persisted FDS outcome", id, executed);
            } catch (RuntimeException failure) {
                // Do not propagate raw DB/Redis errors into startup logs.
                LoggerFactory.getLogger(FdsManualConfiguration.class).warn(
                        "FDS manual command stopped; errorType={}; inspect persisted state before any action",
                        failure.getClass().getSimpleName());
                throw new IllegalStateException("Manual recovery not confirmed; inspect persisted state");
            } finally {
                context.close();
            }
        };
    }

    static void validateMode(Environment env) {
        if (!"none".equalsIgnoreCase(env.getProperty("spring.main.web-application-type"))
                || !env.getProperty("app.fds.aggregation.enabled", Boolean.class, false)
                || env.getProperty("app.fds.recovery.enabled", Boolean.class, false)
                || env.getProperty("app.kafka.consumer.transfer-command.enabled", Boolean.class, false)) {
            throw new IllegalStateException("Manual mode requires non-web FDS with scheduler and consumer disabled");
        }
    }
}
