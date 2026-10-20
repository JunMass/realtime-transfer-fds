package com.example.realtime.operations;

import org.junit.jupiter.api.Test;
import org.springframework.boot.health.autoconfigure.application.AvailabilityHealthContributorAutoConfiguration;
import org.springframework.boot.health.autoconfigure.actuate.endpoint.AvailabilityProbesAutoConfiguration;
import org.springframework.boot.health.autoconfigure.actuate.endpoint.HealthEndpointAutoConfiguration;
import org.springframework.boot.health.autoconfigure.contributor.HealthContributorAutoConfiguration;
import org.springframework.boot.health.autoconfigure.registry.HealthContributorRegistryAutoConfiguration;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.Status;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.availability.ApplicationAvailabilityAutoConfiguration;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.LivenessState;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.assertj.core.api.Assertions.assertThat;

/** In-memory Boot health wiring with fake indicators; no HTTP server, database or Kafka. */
class OperationsHealthGroupsTest {
    @Test void dependencyFailureChangesReadinessButNotLiveness() {
        var databaseUp = new AtomicBoolean(true);
        var consumerUp = new AtomicBoolean(true);
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ApplicationAvailabilityAutoConfiguration.class,
                        AvailabilityHealthContributorAutoConfiguration.class, AvailabilityProbesAutoConfiguration.class,
                        HealthContributorAutoConfiguration.class, HealthContributorRegistryAutoConfiguration.class,
                        HealthEndpointAutoConfiguration.class))
                .withPropertyValues("management.endpoint.health.probes.enabled=true",
                        "management.endpoint.health.group.readiness.include=readinessState,db,transferConsumer",
                        "management.endpoint.health.group.liveness.include=livenessState")
                .withBean("dbHealthIndicator", HealthIndicator.class,
                        () -> () -> databaseUp.get() ? Health.up().build() : Health.down().build())
                .withBean("transferConsumerHealthIndicator", HealthIndicator.class,
                        () -> () -> consumerUp.get() ? Health.up().build() : Health.down().build())
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    AvailabilityChangeEvent.publish(context, LivenessState.CORRECT);
                    AvailabilityChangeEvent.publish(context, ReadinessState.ACCEPTING_TRAFFIC);
                    var endpoint = context.getBean(HealthEndpoint.class);
                    assertThat(endpoint.healthForPath("readiness").getStatus()).isEqualTo(Status.UP);
                    databaseUp.set(false);
                    assertThat(endpoint.healthForPath("readiness").getStatus()).isEqualTo(Status.DOWN);
                    assertThat(endpoint.healthForPath("liveness").getStatus()).isEqualTo(Status.UP);
                    databaseUp.set(true);
                    consumerUp.set(false);
                    assertThat(endpoint.healthForPath("readiness").getStatus()).isEqualTo(Status.DOWN);
                    assertThat(endpoint.healthForPath("liveness").getStatus()).isEqualTo(Status.UP);
                    consumerUp.set(true);
                    AvailabilityChangeEvent.publish(context, ReadinessState.REFUSING_TRAFFIC);
                    assertThat(endpoint.healthForPath("readiness").getStatus()).isEqualTo(Status.OUT_OF_SERVICE);
                });
    }
}
