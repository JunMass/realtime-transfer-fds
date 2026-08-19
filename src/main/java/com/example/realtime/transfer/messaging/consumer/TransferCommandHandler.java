package com.example.realtime.transfer.messaging.consumer;

import com.example.realtime.transfer.messaging.command.TransferCommand;

@FunctionalInterface
public interface TransferCommandHandler {

    void handle(TransferCommand command);
}
