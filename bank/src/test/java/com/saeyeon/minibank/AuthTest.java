package com.saeyeon.minibank;

import com.saeyeon.minibank.member.Member;
import com.saeyeon.minibank.member.MemberRepository;
import com.saeyeon.minibank.member.MemberService;
import com.saeyeon.minibank.member.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 권한을 가짜로 넣지 않고 실제 로그인으로 얻은 세션을 쓴다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=${TEST_DB_URL:jdbc:postgresql://localhost:5433/minibank_test}", "bank.staff-password="})
class AuthTest {
    private static final String PASSWORD = "Test-password-1";

    @Value("${local.server.port}") int port;
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired MemberRepository members;
    @Autowired MemberService memberService;
    @Autowired PasswordEncoder passwordEncoder;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        jdbc.execute("TRUNCATE members RESTART IDENTITY CASCADE");
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private void member(String loginId, Role role) {
        members.save(new Member(loginId, passwordEncoder.encode(PASSWORD), loginId + "이름", role));
    }

    private MockHttpSession login(String loginId) throws Exception {
        return (MockHttpSession) mvc.perform(post("/login").with(csrf())
                        .param("username", loginId).param("password", PASSWORD))
                .andExpect(redirectedUrl("/")).andReturn().getRequest().getSession(false);
    }

    @Test
    void 가입하면_고객이_되고_비밀번호는_해시로_저장된다() throws Exception {
        mvc.perform(post("/signup").with(csrf()).param("loginId", "newuser").param("password", PASSWORD)
                .param("name", "새고객")).andExpect(redirectedUrl("/login?joined"));

        Member saved = members.findByLoginId("newuser").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.CUSTOMER);
        assertThat(saved.getPasswordHash()).startsWith("{bcrypt}").doesNotContain(PASSWORD);
        login("newuser");
    }

    @Test
    void 가입_요청에_관리자_권한을_끼워_넣어도_고객으로_가입된다() throws Exception {
        mvc.perform(post("/signup").with(csrf()).param("loginId", "attacker").param("password", PASSWORD)
                .param("name", "공격자").param("role", "ADMIN")).andExpect(redirectedUrl("/login?joined"));

        assertThat(members.findByLoginId("attacker").orElseThrow().getRole()).isEqualTo(Role.CUSTOMER);
        mvc.perform(get("/admin/members").session(login("attacker"))).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @CsvSource({"abc,Test-password-1", "ABCD,Test-password-1", "a' or '1'='1,Test-password-1", "gooduser,short", "gooduser,비밀번호는영문으로써야해요"})
    void 형식에_맞지_않는_가입은_저장하지_않는다(String loginId, String password) throws Exception {
        mvc.perform(post("/signup").with(csrf()).param("loginId", loginId).param("password", password)
                .param("name", "이름")).andExpect(status().isOk());

        assertThat(members.count()).isZero();
    }

    @Test
    void 같은_아이디로_동시에_가입해도_한_명만_저장된다() throws Exception {
        int attempts = 10;
        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < attempts; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    try {
                        memberService.signUp("sameuser", PASSWORD, "이름");
                        return true;
                    } catch (MemberService.DuplicateLoginIdException exception) {
                        return false;
                    }
                }));
            }
            start.countDown();
            int success = 0;
            for (Future<Boolean> result : results) if (result.get(20, TimeUnit.SECONDS)) success++;
            assertThat(success).isEqualTo(1);
            assertThat(members.count()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void 없는_아이디와_틀린_비밀번호는_같은_응답을_준다() throws Exception {
        member("customer1", Role.CUSTOMER);

        for (String loginId : List.of("customer1", "nobody")) {
            mvc.perform(post("/login").with(csrf()).param("username", loginId).param("password", "wrong-password"))
                    .andExpect(redirectedUrl("/login?error"));
        }
    }

    @ParameterizedTest
    @CsvSource({
            "CUSTOMER,/,200", "CUSTOMER,/counselor/customers,403", "CUSTOMER,/admin/members,403",
            "COUNSELOR,/,200", "COUNSELOR,/counselor/customers,200", "COUNSELOR,/admin/members,403",
            "ADMIN,/,200", "ADMIN,/counselor/customers,200", "ADMIN,/admin/members,200"})
    void 권한마다_열_수_있는_화면이_다르다(Role role, String path, int expected) throws Exception {
        member("tester", role);

        mvc.perform(get(path).session(login("tester"))).andExpect(status().is(expected));
    }

    @Test
    void 로그인하지_않으면_없는_주소도_로그인_화면으로_보낸다() throws Exception {
        for (String path : List.of("/", "/admin/members", "/counselor/customers", "/not-yet-made")) {
            mvc.perform(get(path)).andExpect(status().is3xxRedirection())
                    .andExpect(header().string("Location", containsString("/login")));
        }
    }

    @Test
    void 상담원_목록에는_직원_계정이_보이지_않는다() throws Exception {
        member("customer1", Role.CUSTOMER);
        member("boss", Role.ADMIN);
        member("helper", Role.COUNSELOR);

        mvc.perform(get("/counselor/customers").session(login("helper")))
                .andExpect(content().string(containsString("customer1")))
                .andExpect(content().string(not(containsString("boss"))));
    }

    /** MockMvc에서는 세션 ID 교체가 재현되지 않아 실제 HTTP로 확인한다. */
    @Test
    void 로그인하면_세션_ID가_바뀌고_이전_세션은_쓸_수_없다() throws Exception {
        member("customer1", Role.CUSTOMER);
        HttpClient http = HttpClient.newHttpClient();
        URI loginUri = URI.create("http://localhost:" + port + "/login");
        HttpResponse<String> page = http.send(HttpRequest.newBuilder(loginUri).build(),
                HttpResponse.BodyHandlers.ofString());
        String before = sessionCookie(page);
        Matcher token = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(page.body());
        assertThat(token.find()).isTrue();

        String form = "username=customer1&password=" + PASSWORD + "&_csrf="
                + URLEncoder.encode(token.group(1), StandardCharsets.UTF_8);
        String after = sessionCookie(http.send(HttpRequest.newBuilder(loginUri).header("Cookie", before)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString()));

        assertThat(after).isNotEqualTo(before);
        assertThat(homeStatus(http, after)).isEqualTo(200);
        assertThat(homeStatus(http, before)).isEqualTo(302);
    }

    private static String sessionCookie(HttpResponse<?> response) {
        return response.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
    }

    private int homeStatus(HttpClient http, String cookie) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/"))
                .header("Cookie", cookie).build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    @Test
    void 로그아웃하면_세션이_서버에서_사라진다() throws Exception {
        member("boss", Role.ADMIN);
        MockHttpSession session = login("boss");

        mvc.perform(post("/logout").session(session).with(csrf())).andExpect(redirectedUrl("/login?logout"));

        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void CSRF_토큰이_없는_요청은_거부한다() throws Exception {
        mvc.perform(post("/signup").param("loginId", "newuser").param("password", PASSWORD).param("name", "이름"))
                .andExpect(status().isForbidden());

        assertThat(members.count()).isZero();
    }
}
