package com.saeyeon.minibank.account;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** 입금과 출금이 함께 쓴다. */
public class CashForm {
    @NotBlank(message = "계좌를 선택하세요.")
    private String account;

    @NotNull(message = "금액을 입력하세요.")
    @Min(value = 1, message = "1원 이상 입력하세요.")
    @Max(value = 100_000_000, message = "한 번에 1억 원까지 거래할 수 있습니다.")
    private Long amount;

    private String pin = "";

    public String getAccount() { return account; }
    public void setAccount(String account) { this.account = account; }
    public Long getAmount() { return amount; }
    public void setAmount(Long amount) { this.amount = amount; }
    public String getPin() { return pin; }
    public void setPin(String pin) { this.pin = pin; }
}
