package com.example.realtime.account.exception;

public class DuplicateAccountNumberException extends RuntimeException {

    public DuplicateAccountNumberException() {
        super("이미 존재하는 계좌번호입니다.");
    }

    public DuplicateAccountNumberException(Throwable cause) {
        super("이미 존재하는 계좌번호입니다.", cause);
    }
}
