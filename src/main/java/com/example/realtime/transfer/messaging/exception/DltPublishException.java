package com.example.realtime.transfer.messaging.exception;

public class DltPublishException extends RuntimeException {

    public DltPublishException(Throwable cause) {
        super("DLT publication was not confirmed", cause);
    }
}
