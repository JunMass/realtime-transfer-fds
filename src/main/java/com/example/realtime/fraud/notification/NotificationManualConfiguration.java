package com.example.realtime.fraud.notification;

import com.example.realtime.fraud.service.FdsManualAuthorization;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.slf4j.LoggerFactory;

/** Host-restricted, interactive one-shot command. No HTTP administration endpoint. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.notification.manual.enabled", havingValue = "true")
@Import(NotificationWorkerConfiguration.class)
public class NotificationManualConfiguration {
    enum Action { RETRY, RECOVER, RESUME }

    @Bean ApplicationRunner notificationManualRunner(Environment env, NotificationStateService states,
            NotificationDispatchService dispatcher, ConfigurableApplicationContext context) {
        validateMode(env);
        return args -> {
            try {
                var console = System.console();
                if (console == null) throw new SecurityException("Interactive console required");
                FdsManualAuthorization.verify(env.getProperty("NOTIFICATION_MANUAL_TOKEN_SHA256"),
                        console.readPassword("Notification operator secret: "));
                Action action = Action.valueOf(env.getRequiredProperty("app.notification.manual.action"));
                if (action == Action.RESUME && !env.getProperty(
                        "app.notification.manual.cooldown-reviewed", Boolean.class, false)) {
                    throw new IllegalStateException("Destination cooldown review required");
                }
                var request = request(env);
                switch (action) {
                    case RETRY -> {
                        if (!dispatcher.dispatchManually(request)) {
                            throw new IllegalStateException("Notification manual claim refused");
                        }
                    }
                    case RECOVER -> {
                        if (!states.recoverManually(request)) throw new IllegalStateException("Alert is not expired processing");
                    }
                    case RESUME -> states.resumeDestination(request);
                }
                LoggerFactory.getLogger(NotificationManualConfiguration.class).info(
                        "Notification command completed; action={}; inspect persisted outcome", action);
            } catch (RuntimeException failure) {
                LoggerFactory.getLogger(NotificationManualConfiguration.class).warn(
                        "Notification command stopped; errorType={}; inspect persisted state",
                        failure.getClass().getSimpleName());
                throw new IllegalStateException("Notification command not confirmed; inspect persisted state");
            } finally {
                context.close();
            }
        };
    }

    static NotificationManualRequest request(Environment env) {
        long id = Long.parseLong(env.getRequiredProperty("app.notification.manual.alert-id"));
        if (id != Long.parseLong(env.getRequiredProperty("app.notification.manual.confirm-alert-id"))) {
            throw new IllegalArgumentException("Alert confirmation mismatch");
        }
        return new NotificationManualRequest(id, env.getRequiredProperty("app.notification.manual.operator-id"),
                NotificationManualRequest.Reason.valueOf(env.getRequiredProperty("app.notification.manual.reason")));
    }

    static void validateMode(Environment env) {
        if (!"none".equalsIgnoreCase(env.getProperty("spring.main.web-application-type"))
                || !env.getProperty("app.notification.enabled", Boolean.class, false)
                || env.getProperty("app.notification.dispatch.enabled", Boolean.class, false)
                || env.getProperty("app.fds.manual.enabled", Boolean.class, false)
                || env.getProperty("app.fds.recovery.enabled", Boolean.class, false)
                || env.getProperty("app.kafka.consumer.transfer-command.enabled", Boolean.class, false)
                || !env.getProperty("app.notification.manual.workers-stopped", Boolean.class, false)
                || !env.getProperty("app.notification.manual.duplicate-risk-accepted", Boolean.class, false)) {
            throw new IllegalStateException("Notification manual mode requires isolated non-web execution and acknowledgements");
        }
    }
}
