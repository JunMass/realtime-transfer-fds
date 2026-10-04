package com.example.realtime.operations;

import com.example.realtime.transfer.dto.CreateTransferRequest;
import com.example.realtime.transfer.messaging.producer.TransferCommandProducer;
import com.example.realtime.transfer.service.TransferRequestService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProcessingMetricsTest {
    final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    final ProcessingMetrics metrics = new ProcessingMetrics(registry);
    final TransferCommandProducer producer = mock(TransferCommandProducer.class);
    final CreateTransferRequest request = new CreateTransferRequest(UUID.randomUUID(), 1L, 2L, BigDecimal.TEN);

    @Test void requestOutcomeIsCountedOnceAfterPublicationAndFailuresArePreserved() {
        var service = new TransferRequestService(producer, metrics);
        assertThat(service.requestTransfer(request).requestId()).isEqualTo(request.requestId());
        var accepted = registry.get(ProcessingMetrics.REQUEST).tag("outcome", "ACCEPTED").timer();
        assertThat(accepted.count()).isEqualTo(1);
        assertThat(accepted.totalTime(TimeUnit.NANOSECONDS)).isGreaterThanOrEqualTo(0);
        var failure = new IllegalStateException("secret broker info");
        doThrow(failure).when(producer).publish(any());
        assertThatThrownBy(() -> service.requestTransfer(request)).isSameAs(failure);
        assertThat(registry.get(ProcessingMetrics.REQUEST).tag("outcome", "ERROR").timer().count()).isEqualTo(1);
        assertThat(accepted.count()).isEqualTo(1);
        assertThat(registry.getMeters()).allSatisfy(meter -> {
            assertThat(meter.getId().getTags()).extracting("key").containsExactly("outcome");
            assertThat(meter.getId().toString()).doesNotContain(request.requestId().toString(), "secret");
        });
    }

    @Test void registryFailureCannotReplaceSuccessOrOriginalBusinessException() {
        var broken = mock(MeterRegistry.class);
        when(broken.timer(anyString(), any(String[].class))).thenThrow(new IllegalStateException("secret registry"));
        when(broken.counter(anyString(), any(String[].class))).thenThrow(new IllegalStateException("secret registry"));
        var recording = new ProcessingMetrics(broken);
        var service = new TransferRequestService(producer, recording);
        assertThatCode(() -> service.requestTransfer(request)).doesNotThrowAnyException();
        var failure = new IllegalArgumentException("business failure");
        doThrow(failure).when(producer).publish(any());
        assertThatThrownBy(() -> service.requestTransfer(request)).isSameAs(failure);
        assertThatCode(recording::retry).doesNotThrowAnyException();
        assertThatCode(() -> recording.consumer(ProcessingMetrics.ConsumerOutcome.ERROR, recording.start()))
                .doesNotThrowAnyException();
        assertThatCode(() -> recording.fds(ProcessingMetrics.Source.EVENT, ProcessingMetrics.FdsOutcome.ERROR, recording.start()))
                .doesNotThrowAnyException();
    }

    @Test void fixedSourcesAndOutcomesBoundTheMeterSetAndRetryIsIndependent() {
        for (var source : ProcessingMetrics.Source.values()) {
            for (var outcome : ProcessingMetrics.FdsOutcome.values()) {
                metrics.fds(source, outcome, metrics.start());
                metrics.fds(source, outcome, metrics.start());
                assertThat(registry.get(ProcessingMetrics.FDS).tags("source", source.name(), "outcome", outcome.name())
                        .timer().count()).isEqualTo(2);
            }
        }
        assertThat(registry.getMeters()).hasSize(12);
        metrics.retry();
        metrics.retry();
        assertThat(registry.get(ProcessingMetrics.RETRY).counter().count()).isEqualTo(2);
    }
}
