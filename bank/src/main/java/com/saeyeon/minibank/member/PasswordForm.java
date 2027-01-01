package com.saeyeon.minibank.member;

import jakarta.validation.constraints.Pattern;

public class PasswordForm {
    private String password = "";

    @Pattern(regexp = "[\\x21-\\x7E]{10,64}", message = "공백 없이 영문·숫자·특수문자 10~64자로 입력하세요.")
    private String newPassword = "";

    private String confirm = "";

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getNewPassword() { return newPassword; }
    public void setNewPassword(String newPassword) { this.newPassword = newPassword; }
    public String getConfirm() { return confirm; }
    public void setConfirm(String confirm) { this.confirm = confirm; }
}
