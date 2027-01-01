package com.saeyeon.minibank.member;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** 가입 화면으로는 직원이 될 수 없으므로 실습용 직원 계정을 시작할 때 만든다. */
@Component
public class StaffAccountInitializer implements ApplicationRunner {
    private final MemberRepository members;
    private final MemberService memberService;
    private final String staffPassword;

    public StaffAccountInitializer(MemberRepository members, MemberService memberService,
                                   @Value("${bank.staff-password}") String staffPassword) {
        this.members = members;
        this.memberService = memberService;
        this.staffPassword = staffPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (staffPassword.isBlank()) return;
        createIfAbsent("admin", "관리자", Role.ADMIN);
        createIfAbsent("counselor", "상담원", Role.COUNSELOR);
    }

    private void createIfAbsent(String loginId, String name, Role role) {
        if (!members.existsByLoginId(loginId)) memberService.create(loginId, staffPassword, name, role);
    }
}
