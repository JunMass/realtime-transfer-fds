package com.example.realtime.transfer.exception;

public class InvalidTransferStateException extends RuntimeException {

    public InvalidTransferStateException() {
        super("이체 상태를 변경할 수 없습니다.");
    }
}
