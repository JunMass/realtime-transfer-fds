package com.example.realtime.transfer.service;

import com.example.realtime.transfer.dto.CreateTransferRequest;
import com.example.realtime.transfer.dto.TransferAcceptedResponse;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.producer.TransferCommandProducer;
import org.springframework.stereotype.Service;

import java.util.Objects;
import com.example.realtime.operations.ProcessingMetrics;
import org.springframework.beans.factory.annotation.Autowired;

@Service
public class TransferRequestService {

    private final TransferCommandProducer transferCommandProducer;
    private final ProcessingMetrics metrics;

    public TransferRequestService(TransferCommandProducer transferCommandProducer) {
        this(transferCommandProducer, ProcessingMetrics.noop());
    }

    @Autowired
    public TransferRequestService(TransferCommandProducer transferCommandProducer, ProcessingMetrics metrics) {
        this.transferCommandProducer = transferCommandProducer;
        this.metrics = Objects.requireNonNull(metrics);
    }

    public TransferAcceptedResponse requestTransfer(
            CreateTransferRequest request
    ) {
        long started = metrics.start();
        var outcome = ProcessingMetrics.RequestOutcome.ERROR;
        try {
            Objects.requireNonNull(request, "request must not be null");

            TransferCommand command = new TransferCommand(
                    request.requestId(),
                    request.sourceAccountId(),
                    request.targetAccountId(),
                    request.amount()
            );

            transferCommandProducer.publish(command);

            var response = new TransferAcceptedResponse(command.requestId());
            outcome = ProcessingMetrics.RequestOutcome.ACCEPTED;
            return response;
        } finally {
            metrics.request(outcome, started);
        }
    }
}
