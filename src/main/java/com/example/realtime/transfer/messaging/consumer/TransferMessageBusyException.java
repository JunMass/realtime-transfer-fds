package com.example.realtime.transfer.messaging.consumer;

/** Another database transaction still owns this message; never turn this into a DLT decision. */
public class TransferMessageBusyException extends RuntimeException {
    public TransferMessageBusyException(Throwable cause) {
        super("Transfer message is being processed by another transaction", cause);
    }
}
