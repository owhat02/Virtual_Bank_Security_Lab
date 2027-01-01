package com.saeyeon.minibank.member;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 사용자가 정할 수 있는 값만 둔다. role을 넣으면 요청에 role=ADMIN을 끼워 관리자가 될 수 있다. */
public class SignupForm {
    @NotNull
    @Pattern(regexp = "[a-z0-9]{4,20}", message = "영문 소문자와 숫자 4~20자로 입력하세요.")
    private String loginId;

    /** BCrypt는 72바이트까지만 처리하므로 길이를 제한한다. */
    @NotNull
    @Pattern(regexp = "[\\x21-\\x7E]{10,64}", message = "공백 없이 영문·숫자·특수문자 10~64자로 입력하세요.")
    private String password;

    @NotBlank(message = "이름을 입력하세요.")
    @Size(max = 30, message = "30자 이하로 입력하세요.")
    private String name;

    public String getLoginId() { return loginId; }
    public void setLoginId(String loginId) { this.loginId = loginId; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
}
