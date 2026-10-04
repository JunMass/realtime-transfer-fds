package com.example.realtime.fraud.notification;

import org.junit.jupiter.api.Test;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationDispatchServiceTest {
    final NotificationStateService states = mock(NotificationStateService.class);
    final SlackWebhookClient client = mock(SlackWebhookClient.class);
    final NotificationDispatchService dispatcher = new NotificationDispatchService(states, client);
    final NotificationStateService.Attempt attempt = new NotificationStateService.Attempt(7, 1, "message");

    @Test void claimThenSendThenPersistExactlyOnce() {
        when(states.begin(7)).thenReturn(Optional.of(attempt));
        when(client.send("message")).thenReturn(SlackDeliveryResult.sent());
        when(states.finish(attempt, SlackDeliveryResult.sent())).thenReturn(true);
        dispatcher.dispatch(7);
        var order = inOrder(states, client);
        order.verify(states).begin(7);
        order.verify(client).send("message");
        order.verify(states).finish(attempt, SlackDeliveryResult.sent());
        order.verifyNoMoreInteractions();
    }
    @Test void noClaimOrFailedClaimCommitDoesNotSend() {
        when(states.begin(7)).thenReturn(Optional.empty());
        dispatcher.dispatch(7);
        when(states.begin(7)).thenThrow(new IllegalStateException("uncertain commit"));
        assertThatThrownBy(() -> dispatcher.dispatch(7)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(client);
    }
    @Test void failedResultCommitIsNotConvertedToGuessedFailureOrRetried() {
        when(states.begin(7)).thenReturn(Optional.of(attempt));
        when(client.send("message")).thenReturn(SlackDeliveryResult.sent());
        when(states.finish(attempt, SlackDeliveryResult.sent())).thenThrow(new IllegalStateException());
        assertThatThrownBy(() -> dispatcher.dispatch(7)).isInstanceOf(IllegalStateException.class);
        verify(client, times(1)).send("message");
        verify(states, times(1)).finish(attempt, SlackDeliveryResult.sent());
        verify(states).inspectAttempt(attempt);
    }
    @Test void manualClaimCommitMustReturnBeforeHttpAndRefusalDoesNotSend() {
        var request = new NotificationManualRequest(7, "operator-1", NotificationManualRequest.Reason.DELIVERY_REVIEWED);
        when(states.beginManual(request)).thenReturn(Optional.empty());
        assertThat(dispatcher.dispatchManually(request)).isFalse();
        verifyNoInteractions(client);
        when(states.beginManual(request)).thenReturn(Optional.of(attempt));
        when(client.send("message")).thenReturn(SlackDeliveryResult.sent());
        when(states.finish(attempt, SlackDeliveryResult.sent())).thenReturn(true);
        assertThat(dispatcher.dispatchManually(request)).isTrue();
        verify(client, times(1)).send("message");
    }
    @Test void uncertainCommitRechecksButStillStopsWithoutResendingEvenIfSent() {
        when(states.begin(7)).thenReturn(Optional.of(attempt));
        when(client.send("message")).thenReturn(SlackDeliveryResult.sent());
        when(states.finish(attempt, SlackDeliveryResult.sent())).thenThrow(new IllegalStateException("secret"));
        when(states.inspectAttempt(attempt)).thenReturn(com.example.realtime.fraud.domain.NotificationStatus.SENT);
        assertThatThrownBy(() -> dispatcher.dispatch(7)).hasMessageContaining("persistedStatus=SENT").hasNoCause();
        verify(client, times(1)).send("message");
    }
    @Test void transportInterruptLeavesClaimForExplicitRecovery() {
        when(states.begin(7)).thenReturn(Optional.of(attempt));
        when(client.send("message")).thenThrow(new IllegalStateException());
        assertThatThrownBy(() -> dispatcher.dispatch(7)).isInstanceOf(IllegalStateException.class);
        verify(states, never()).finish(any(), any());
    }
    @Test void staleResultStopsCaller() {
        when(states.begin(7)).thenReturn(Optional.of(attempt));
        when(client.send("message")).thenReturn(SlackDeliveryResult.sent());
        when(states.finish(attempt, SlackDeliveryResult.sent())).thenReturn(false);
        assertThatThrownBy(() -> dispatcher.dispatch(7)).isInstanceOf(IllegalStateException.class);
    }
    @Test void transactionBoundariesAreDeclaredOnSeparateBeans() throws Exception {
        assertThat(NotificationStateService.class.getAnnotation(org.springframework.transaction.annotation.Transactional.class).propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(NotificationDispatchService.class.getMethod("dispatch", long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class).propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED);
        // Annotation inspection is not a real transaction integration test.
    }
}
