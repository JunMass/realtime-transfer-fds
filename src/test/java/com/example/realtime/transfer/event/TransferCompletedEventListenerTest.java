package com.example.realtime.transfer.event;

import com.example.realtime.transfer.service.TransferPostCommitService;
import com.example.realtime.fraud.service.FdsProcessingService;
import org.springframework.beans.factory.ObjectProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class TransferCompletedEventListenerTest {

    @Mock
    private TransferPostCommitService postCommitService;

    @Mock
    private ObjectProvider<FdsProcessingService> fds;

    @Test
    @ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
    void invokesFdsAfterVerificationAndIsolatesItsFailure(org.springframework.boot.test.system.CapturedOutput logs) {
        var event = completedEvent();
        var processing = org.mockito.Mockito.mock(FdsProcessingService.class);
        org.mockito.Mockito.when(fds.getIfAvailable()).thenReturn(processing);
        doThrow(new IllegalStateException("FDS failed")).when(processing).process(event);
        assertThatCode(() -> listener.onTransferCompleted(event)).doesNotThrowAnyException();
        var order = org.mockito.Mockito.inOrder(postCommitService, processing);
        order.verify(postCommitService).process(event);
        order.verify(processing).process(event);
        org.assertj.core.api.Assertions.assertThat(logs.getAll()).doesNotContain("FDS failed");
    }

    @InjectMocks
    private TransferCompletedEventListener listener;

    @Test
    void delegatesCommittedEventToPostCommitService() {
        TransferCompletedEvent event = completedEvent();

        listener.onTransferCompleted(event);

        verify(postCommitService).process(event);
    }

    @Test
    void isolatesPostCommitFailureFromEventPublisher() {
        TransferCompletedEvent event = completedEvent();
        doThrow(new RuntimeException("post-commit processing failed"))
                .when(postCommitService)
                .process(event);

        assertThatCode(() -> listener.onTransferCompleted(event))
                .doesNotThrowAnyException();

        verify(postCommitService).process(event);
    }

    @Test void asyncDispatchOnlyAfterSuccessfulVerification() {
        var dispatcher = org.mockito.Mockito.mock(FdsEventDispatcher.class);
        var async = new TransferCompletedEventListener(postCommitService, fds, dispatcher);
        var ok = completedEvent();
        var bad = completedEvent();
        org.mockito.Mockito.doNothing().when(postCommitService).process(ok);
        doThrow(new IllegalStateException()).when(postCommitService).process(bad);
        async.onTransferCompleted(ok);
        async.onTransferCompleted(bad);
        var order = org.mockito.Mockito.inOrder(postCommitService, dispatcher);
        order.verify(postCommitService).process(ok);
        order.verify(dispatcher).submit(ok);
        org.mockito.Mockito.verifyNoMoreInteractions(dispatcher);
        org.mockito.Mockito.verifyNoInteractions(fds);
    }

    private TransferCompletedEvent completedEvent() {
        return new TransferCompletedEvent(
                UUID.randomUUID(),
                TransferCompletedEvent.CURRENT_VERSION,
                100L,
                UUID.randomUUID(),
                1L,
                2L,
                new BigDecimal("1000.00"),
                Instant.parse("2026-09-08T00:00:00Z")
        );
    }
}
