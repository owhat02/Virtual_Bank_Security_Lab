package com.saeyeon.minibank.member;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** 모든 화면의 상단 메뉴가 이름과 권한을 쓰므로 me라는 이름으로 넣어 준다. 로그인 전에는 null이다. */
@ControllerAdvice
public class CurrentMemberAdvice {
    private final MemberRepository members;

    public CurrentMemberAdvice(MemberRepository members) {
        this.members = members;
    }

    @ModelAttribute("me")
    public Member me(Authentication authentication) {
        return authentication == null ? null : members.findByLoginId(authentication.getName()).orElse(null);
    }
}
