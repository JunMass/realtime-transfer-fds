package com.example.realtime.transfer.exception;

public class TransferRequestConflictException extends RuntimeException {

    public TransferRequestConflictException() {
        super("동일한 요청 식별자에 다른 이체 정보가 존재합니다.");
    }
}
