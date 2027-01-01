package com.saeyeon.minibank.account;

/** 메시지를 이체 화면에 그대로 보여 준다. */
public class TransferException extends RuntimeException {
    public TransferException(String message) {
        super(message);
    }
}
