package com.saeyeon.minibank.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class OpenForm {
    @NotBlank(message = "통장 이름을 입력하세요.")
    @Size(max = 20, message = "20자 이하로 입력하세요.")
    private String alias = "SY 입출금통장";

    @Pattern(regexp = "[0-9]{4}", message = "숫자 4자리로 입력하세요.")
    private String pin = "";

    private String pinConfirm = "";

    private String password = "";

    public String getAlias() { return alias; }
    public void setAlias(String alias) { this.alias = alias; }
    public String getPin() { return pin; }
    public void setPin(String pin) { this.pin = pin; }
    public String getPinConfirm() { return pinConfirm; }
    public void setPinConfirm(String pinConfirm) { this.pinConfirm = pinConfirm; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
}
