package com.saeyeon.minibank.member;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class MemberService {
    public static class DuplicateLoginIdException extends RuntimeException {}

    private final MemberRepository members;
    private final PasswordEncoder passwordEncoder;

    public MemberService(MemberRepository members, PasswordEncoder passwordEncoder) {
        this.members = members;
        this.passwordEncoder = passwordEncoder;
    }

    /** 가입으로 만들 수 있는 권한은 고객뿐이다. */
    public void signUp(String loginId, String rawPassword, String name) {
        create(loginId, rawPassword, name, Role.CUSTOMER);
    }

    void create(String loginId, String rawPassword, String name, Role role) {
        if (members.existsByLoginId(loginId)) throw new DuplicateLoginIdException();
        try {
            members.saveAndFlush(new Member(loginId, passwordEncoder.encode(rawPassword), name.strip(), role));
        } catch (DataIntegrityViolationException exception) {
            // 같은 아이디로 동시에 가입하면 위 확인을 둘 다 통과하고, DB의 UNIQUE 제약이 하나를 막는다
            if (members.existsByLoginId(loginId)) throw new DuplicateLoginIdException();
            throw exception;
        }
    }
}
