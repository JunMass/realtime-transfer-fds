package com.example.realtime.account.exception;

public class BalanceLimitExceededException extends IllegalArgumentException {

    public BalanceLimitExceededException(IllegalArgumentException cause) {
        super(cause.getMessage(), cause);
    }
}
