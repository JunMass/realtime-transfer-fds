package com.example.realtime.transfer.service;

import com.example.realtime.transfer.dto.CreateTransferRequest;
import com.example.realtime.transfer.dto.TransferAcceptedResponse;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.exception.KafkaPublishException;
import com.example.realtime.transfer.messaging.producer.TransferCommandProducer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class TransferRequestServiceTest {

    private static final UUID REQUEST_ID =
            UUID.fromString("6a8f4bd1-4c37-4b45-87fd-0de43e0bc190");

    @Mock
    private TransferCommandProducer transferCommandProducer;

    @Mock
    private com.example.realtime.operations.ProcessingMetrics metrics;

    @InjectMocks
    private TransferRequestService transferRequestService;

    @Test
    void publishesCommandAndReturnsAcceptedRequestId() {
        CreateTransferRequest request = request();

        TransferAcceptedResponse response = transferRequestService.requestTransfer(request);

        ArgumentCaptor<TransferCommand> commandCaptor =
                ArgumentCaptor.forClass(TransferCommand.class);
        verify(transferCommandProducer).publish(commandCaptor.capture());
        TransferCommand command = commandCaptor.getValue();
        assertThat(command.requestId()).isEqualTo(REQUEST_ID);
        assertThat(command.sourceAccountId()).isEqualTo(1L);
        assertThat(command.targetAccountId()).isEqualTo(2L);
        assertThat(command.amount()).isEqualByComparingTo("50000.00");
        assertThat(response.requestId()).isEqualTo(REQUEST_ID);
    }

    @Test
    void rejectsNullRequestWithoutPublishing() {
        assertThatThrownBy(() -> transferRequestService.requestTransfer(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("request must not be null");
        verify(transferCommandProducer, never()).publish(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void doesNotReturnAcceptedResponseWhenPublishingFails() {
        CreateTransferRequest request = request();
        KafkaPublishException publishException =
                new KafkaPublishException(new IllegalStateException("broker unavailable"));
        doThrow(publishException)
                .when(transferCommandProducer)
                .publish(org.mockito.ArgumentMatchers.any(TransferCommand.class));

        assertThatThrownBy(() -> transferRequestService.requestTransfer(request))
                .isSameAs(publishException);
    }

    private CreateTransferRequest request() {
        return new CreateTransferRequest(
                REQUEST_ID,
                1L,
                2L,
                new BigDecimal("50000.00")
        );
    }
}
