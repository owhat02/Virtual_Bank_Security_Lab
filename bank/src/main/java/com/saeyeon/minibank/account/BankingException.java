package com.saeyeon.minibank.account;

/** 처리할 수 없는 거래. 메시지를 화면에 그대로 보여 준다. */
public class BankingException extends RuntimeException {
    public BankingException(String message) {
        super(message);
    }
}
