package com.example.realtime.transfer.messaging.producer;

/** Controlled DLT metadata; never use exception messages or user input as error codes. */
public enum TransferDltErrorCode {
    INVALID_MESSAGE,
    ACCOUNT_NOT_FOUND,
    INSUFFICIENT_BALANCE,
    BALANCE_LIMIT_EXCEEDED,
    REQUEST_CONFLICT,
    RETRIES_EXHAUSTED
}
