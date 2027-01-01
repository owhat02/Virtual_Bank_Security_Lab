package com.saeyeon.minibank.security;

import com.saeyeon.minibank.member.MemberRepository;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/** CSRF 검사와 로그인할 때 세션 ID 교체는 Spring Security 기본값을 그대로 쓴다. */
@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/login", "/signup", "/css/**").permitAll()
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .requestMatchers("/counselor/**").hasAnyRole("COUNSELOR", "ADMIN")
                        // 새 주소를 추가하고 규칙을 빠뜨려도 로그인 없이는 열리지 않는다
                        .anyRequest().authenticated())
                .formLogin(login -> login.loginPage("/login").defaultSuccessUrl("/", true))
                .logout(logout -> logout.logoutSuccessUrl("/login?logout").deleteCookies("JSESSIONID"))
                .headers(headers -> headers.contentSecurityPolicy(csp -> csp.policyDirectives(
                        "default-src 'self'; object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'")))
                .build();
    }

    @Bean
    UserDetailsService userDetailsService(MemberRepository members) {
        return loginId -> members.findByLoginId(loginId)
                .map(member -> User.withUsername(member.getLoginId())
                        .password(member.getPasswordHash())
                        .roles(member.getRole().name())
                        .build())
                .orElseThrow(() -> new UsernameNotFoundException("로그인 실패"));
    }

    /** 기본 알고리즘은 BCrypt. 저장값 앞에 {bcrypt}가 붙어 나중에 알고리즘을 바꿀 수 있다. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
