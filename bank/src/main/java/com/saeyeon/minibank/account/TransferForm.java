package com.saeyeon.minibank.account;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class TransferForm {
    @NotBlank(message = "출금 계좌를 선택하세요.")
    private String fromAccount;

    @NotBlank(message = "받는 계좌번호를 입력하세요.")
    private String toAccount;

    @NotNull(message = "금액을 입력하세요.")
    @Min(value = 1, message = "1원 이상 입력하세요.")
    @Max(value = 100_000_000, message = "한 번에 1억 원까지 송금할 수 있습니다.")
    private Long amount;

    @Size(max = 50, message = "50자 이하로 입력하세요.")
    private String memo = "";

    private String pin = "";

    public String getFromAccount() { return fromAccount; }
    public void setFromAccount(String fromAccount) { this.fromAccount = fromAccount; }
    public String getToAccount() { return toAccount; }
    public void setToAccount(String toAccount) { this.toAccount = toAccount; }
    public Long getAmount() { return amount; }
    public void setAmount(Long amount) { this.amount = amount; }
    public String getMemo() { return memo; }
    public void setMemo(String memo) { this.memo = memo; }
    public String getPin() { return pin; }
    public void setPin(String pin) { this.pin = pin; }
}
