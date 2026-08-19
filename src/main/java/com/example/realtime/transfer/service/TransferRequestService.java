package com.example.realtime.transfer.service;

import com.example.realtime.transfer.dto.CreateTransferRequest;
import com.example.realtime.transfer.dto.TransferAcceptedResponse;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.producer.TransferCommandProducer;
import org.springframework.stereotype.Service;

import java.util.Objects;

@Service
public class TransferRequestService {

    private final TransferCommandProducer transferCommandProducer;

    public TransferRequestService(
            TransferCommandProducer transferCommandProducer
    ) {
        this.transferCommandProducer = transferCommandProducer;
    }

    public TransferAcceptedResponse requestTransfer(
            CreateTransferRequest request
    ) {
        Objects.requireNonNull(request, "request must not be null");

        TransferCommand command = new TransferCommand(
                request.requestId(),
                request.sourceAccountId(),
                request.targetAccountId(),
                request.amount()
        );

        transferCommandProducer.publish(command);

        return new TransferAcceptedResponse(command.requestId());
    }
}