package com.saeyeon.minibank;

import com.saeyeon.minibank.account.Account;
import com.saeyeon.minibank.account.AccountRepository;
import com.saeyeon.minibank.account.AccountService;
import com.saeyeon.minibank.account.BankingException;
import com.saeyeon.minibank.account.TransactionRepository;
import com.saeyeon.minibank.member.Member;
import com.saeyeon.minibank.member.MemberRepository;
import com.saeyeon.minibank.member.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=${TEST_DB_URL:jdbc:postgresql://localhost:5433/minibank_test}", "bank.staff-password="})
class BankTest {
    private static final String PASSWORD = "Test-password-1";
    private static final String PIN = "1234";

    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired MemberRepository members;
    @Autowired AccountRepository accounts;
    @Autowired AccountService accountService;
    @Autowired TransactionRepository transactions;
    @Autowired PasswordEncoder passwordEncoder;
    MockMvc mvc;
    Account alice;
    Account bob;

    @BeforeEach
    void setUp() {
        jdbc.execute("TRUNCATE members RESTART IDENTITY CASCADE");
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        members.save(new Member("alice", passwordEncoder.encode(PASSWORD), "앨리스", Role.CUSTOMER));
        members.save(new Member("bob", passwordEncoder.encode(PASSWORD), "밥", Role.CUSTOMER));
        alice = openWithMillion("alice");
        bob = openWithMillion("bob");
    }

    private Account openWithMillion(String loginId) {
        Account account = accountService.open(loginId, PASSWORD, "테스트 통장", PIN);
        accountService.deposit(loginId, account.getAccountNumber(), 1_000_000, PIN);
        return account;
    }

    private long balance(Account account) {
        return accounts.findById(account.getId()).orElseThrow().getBalance();
    }

    /** 원장의 입금 합계에서 출금 합계를 뺀 값. */
    private long ledger(Account account) {
        return jdbc.queryForObject("""
                SELECT sum(CASE WHEN type IN ('TRANSFER_OUT', 'WITHDRAW') THEN -amount ELSE amount END) FROM transactions WHERE account_id = ?
                """, Long.class, account.getId());
    }

    private ResultActions transfer(String loginId, String from, String to, String amount) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post("/transfer").with(user(loginId)).with(csrf())
                .param("fromAccount", from).param("toAccount", to).param("amount", amount).param("memo", "점심값").param("pin", PIN));
    }

    private ResultActions post(String loginId, String path, String... params) throws Exception {
        var request = MockMvcRequestBuilders.post(path).with(user(loginId)).with(csrf());
        for (int i = 0; i < params.length; i += 2) request.param(params[i], params[i + 1]);
        return mvc.perform(request);
    }

    @Test
    void 로그인_비밀번호를_확인하고_잔액_0원으로_개설한다() throws Exception {
        post("alice", "/accounts", "alias", "생활비", "pin", "5678", "pinConfirm", "5678", "password", PASSWORD)
                .andExpect(status().is3xxRedirection());

        List<Account> mine = accounts.findByMemberLoginIdAndClosedAtIsNullOrderById("alice");
        assertThat(mine).hasSize(2);
        Account opened = mine.get(1);
        assertThat(opened.getAccountNumber()).matches("9000-\\d{4}-\\d{4}").isNotEqualTo(alice.getAccountNumber());
        assertThat(opened.getBalance()).isZero();
        assertThat(opened.getPinHash()).startsWith("{bcrypt}");
    }

    @ParameterizedTest
    @CsvSource({"5678,5678,wrong-password", "5678,5679," + PASSWORD, "567,567," + PASSWORD, "abcd,abcd," + PASSWORD})
    void 본인_확인이나_계좌_비밀번호가_잘못되면_개설하지_않는다(String pin, String confirm, String password) throws Exception {
        post("alice", "/accounts", "alias", "생활비", "pin", pin, "pinConfirm", confirm, "password", password)
                .andExpect(status().isOk());

        assertThat(accounts.count()).isEqualTo(2);
    }

    @Test
    void 입금과_출금이_잔액과_원장에_반영된다() throws Exception {
        post("alice", "/deposit", "account", alice.getAccountNumber(), "amount", "50000", "pin", PIN)
                .andExpect(redirectedUrl("/receipt"));
        post("alice", "/withdraw", "account", alice.getAccountNumber(), "amount", "250000", "pin", PIN)
                .andExpect(redirectedUrl("/receipt"));

        assertThat(balance(alice)).isEqualTo(800_000).isEqualTo(ledger(alice));
        mvc.perform(get("/").with(user("alice"))).andExpect(content().string(containsString("-250,000원")));
    }

    @Test
    void 계좌_비밀번호가_틀리면_돈이_움직이지_않는다() throws Exception {
        for (String path : List.of("/deposit", "/withdraw")) {
            post("alice", path, "account", alice.getAccountNumber(), "amount", "1000", "pin", "0000")
                    .andExpect(content().string(containsString("계좌 비밀번호가 올바르지 않습니다.")));
        }
        post("alice", "/transfer", "fromAccount", alice.getAccountNumber(), "toAccount", bob.getAccountNumber(),
                "amount", "1000", "pin", "0000")
                .andExpect(content().string(containsString("계좌 비밀번호가 올바르지 않습니다.")));

        assertThat(balance(alice)).isEqualTo(1_000_000);
        assertThat(balance(bob)).isEqualTo(1_000_000);
    }

    @Test
    void 남의_계좌로는_입금_출금_관리를_할_수_없다() throws Exception {
        for (String path : List.of("/deposit", "/withdraw")) {
            post("alice", path, "account", bob.getAccountNumber(), "amount", "1000", "pin", PIN)
                    .andExpect(content().string(containsString("내 계좌를 찾을 수 없습니다.")));
        }
        mvc.perform(get("/accounts/" + bob.getId() + "/manage").with(user("alice"))).andExpect(status().isNotFound());
        post("alice", "/accounts/" + bob.getId() + "/pin", "password", PASSWORD, "newPin", "9999", "newPinConfirm", "9999")
                .andExpect(status().isNotFound());
        post("alice", "/accounts/" + bob.getId() + "/close", "password", PASSWORD).andExpect(status().isNotFound());

        assertThat(balance(bob)).isEqualTo(1_000_000);
        accountService.withdraw("bob", bob.getAccountNumber(), 1000, PIN);
    }

    @Test
    void 송금_확인_화면은_받는_사람을_보여_주고_돈은_움직이지_않는다() throws Exception {
        post("alice", "/transfer/confirm", "fromAccount", alice.getAccountNumber(), "toAccount", bob.getAccountNumber(),
                "amount", "1000").andExpect(status().isOk()).andExpect(content().string(containsString("밥")));

        assertThat(balance(alice)).isEqualTo(1_000_000);
    }

    @Test
    void 계좌_비밀번호를_바꾸면_새_비밀번호만_쓸_수_있다() throws Exception {
        String path = "/accounts/" + alice.getId() + "/pin";
        post("alice", path, "password", "wrong-password", "newPin", "9999", "newPinConfirm", "9999");
        accountService.withdraw("alice", alice.getAccountNumber(), 1000, PIN);

        post("alice", path, "password", PASSWORD, "newPin", "9999", "newPinConfirm", "9999");
        assertThatThrownBy(() -> accountService.withdraw("alice", alice.getAccountNumber(), 1000, PIN))
                .isInstanceOf(BankingException.class);
        accountService.withdraw("alice", alice.getAccountNumber(), 1000, "9999");
    }

    @Test
    void 잔액이_0원인_계좌만_해지되고_해지하면_거래할_수_없다() throws Exception {
        String path = "/accounts/" + alice.getId() + "/close";
        post("alice", path, "password", PASSWORD).andExpect(redirectedUrl("/accounts/" + alice.getId() + "/manage"));
        assertThat(accounts.findById(alice.getId()).orElseThrow().isClosed()).isFalse();

        accountService.withdraw("alice", alice.getAccountNumber(), 1_000_000, PIN);
        post("alice", path, "password", PASSWORD).andExpect(redirectedUrl("/?closed"));
        assertThat(accounts.findById(alice.getId()).orElseThrow().isClosed()).isTrue();
        assertThatThrownBy(() -> accountService.transfer(bob.getAccountNumber(), alice.getAccountNumber(), 1000, "", PIN))
                .isInstanceOf(BankingException.class).hasMessageContaining("받는 계좌");
    }

    @Test
    void 현재_비밀번호를_확인하고_로그인_비밀번호를_바꾼다() throws Exception {
        String next = "New-password-22";
        post("alice", "/profile/password", "password", "wrong-password", "newPassword", next, "confirm", next)
                .andExpect(status().isOk());
        post("alice", "/profile/password", "password", PASSWORD, "newPassword", next, "confirm", "New-password-33")
                .andExpect(status().isOk());
        assertThat(passwordEncoder.matches(PASSWORD, members.findByLoginId("alice").orElseThrow().getPasswordHash())).isTrue();

        post("alice", "/profile/password", "password", PASSWORD, "newPassword", next, "confirm", next)
                .andExpect(redirectedUrl("/profile?changed"));
        assertThat(passwordEncoder.matches(next, members.findByLoginId("alice").orElseThrow().getPasswordHash())).isTrue();
    }

    @Test
    void 이체하면_양쪽_잔액과_거래내역이_바뀐다() throws Exception {
        transfer("alice", alice.getAccountNumber(), bob.getAccountNumber(), "300000").andExpect(redirectedUrl("/receipt"));

        assertThat(balance(alice)).isEqualTo(700_000).isEqualTo(ledger(alice));
        assertThat(balance(bob)).isEqualTo(1_300_000).isEqualTo(ledger(bob));
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT transfer_id) FROM transactions", Integer.class)).isEqualTo(1);
        mvc.perform(get("/accounts/" + bob.getId()).with(user("bob"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("1,300,000")))
                .andExpect(content().string(containsString("이체 입금")));
    }

    @Test
    void 메모로_거래를_검색한다() {
        accountService.transfer(alice.getAccountNumber(), bob.getAccountNumber(), 1000, "점심값", PIN);
        accountService.transfer(alice.getAccountNumber(), bob.getAccountNumber(), 2000, "책값", PIN);

        assertThat(transactions.search(alice.getId(), "점심")).extracting(TransactionRepository.Entry::amount)
                .containsExactly(1000L);
        assertThat(transactions.search(alice.getId(), "")).hasSize(3);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1000001", "0", "-5000", "", "abc", "100000001"})
    void 처리할_수_없는_금액이면_아무것도_바뀌지_않는다(String amount) throws Exception {
        transfer("alice", alice.getAccountNumber(), bob.getAccountNumber(), amount).andExpect(status().isOk());

        assertThat(balance(alice)).isEqualTo(1_000_000);
        assertThat(balance(bob)).isEqualTo(1_000_000);
    }

    @Test
    void 없는_계좌나_같은_계좌로는_이체할_수_없다() {
        assertThatThrownBy(() -> accountService.transfer(alice.getAccountNumber(), "9000-9999-9999", 1000, "", PIN))
                .isInstanceOf(BankingException.class).hasMessageContaining("받는 계좌");
        assertThatThrownBy(() -> accountService.transfer(alice.getAccountNumber(), alice.getAccountNumber(), 1000, "", PIN))
                .isInstanceOf(BankingException.class).hasMessageContaining("같은 계좌");
        assertThat(balance(alice)).isEqualTo(1_000_000);
    }

    @Test
    void 동시에_이체해도_잔액보다_많이_나가지_않는다() throws Exception {
        // 100만 원에서 10만 원씩 20번: 10번만 성공해야 한다
        List<Runnable> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tasks.add(() -> accountService.transfer(alice.getAccountNumber(), bob.getAccountNumber(), 100_000, "", PIN));
        }

        assertThat(runTogether(tasks)).isEqualTo(10);
        assertThat(balance(alice)).isZero().isEqualTo(ledger(alice));
        assertThat(balance(bob)).isEqualTo(2_000_000).isEqualTo(ledger(bob));
    }

    @Test
    void 서로에게_동시에_이체해도_멈추지_않는다() throws Exception {
        List<Runnable> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            Account from = i % 2 == 0 ? alice : bob;
            Account to = i % 2 == 0 ? bob : alice;
            tasks.add(() -> accountService.transfer(from.getAccountNumber(), to.getAccountNumber(), 1000, "", PIN));
        }

        assertThat(runTogether(tasks)).isEqualTo(20);
        assertThat(balance(alice)).isEqualTo(1_000_000).isEqualTo(ledger(alice));
        assertThat(balance(bob)).isEqualTo(1_000_000).isEqualTo(ledger(bob));
    }

    /** 잔액 부족은 실패로 세고, 교착 상태 같은 다른 오류는 테스트를 실패시킨다. */
    private int runTogether(List<Runnable> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Boolean>> results = new ArrayList<>();
            for (Runnable task : tasks) {
                results.add(pool.submit(() -> {
                    start.await();
                    try {
                        task.run();
                        return true;
                    } catch (BankingException exception) {
                        return false;
                    }
                }));
            }
            start.countDown();
            int success = 0;
            for (Future<Boolean> result : results) if (result.get(20, TimeUnit.SECONDS)) success++;
            return success;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void 전체_계좌는_관리자만_본다() throws Exception {
        mvc.perform(get("/admin/accounts").with(user("alice").roles("CUSTOMER"))).andExpect(status().isForbidden());
        mvc.perform(get("/admin/accounts").with(user("admin").roles("ADMIN"))).andExpect(status().isOk())
                .andExpect(content().string(containsString(bob.getAccountNumber())));
    }

    @Test
    void 없는_계좌_화면은_404다() throws Exception {
        mvc.perform(get("/accounts/999999").with(user("alice"))).andExpect(status().isNotFound());
    }

    // 아래는 v1.0에 일부러 둔 취약점이 실제로 동작하는지 확인한다. 고친 뒤에는 막히는 테스트로 바꾼다.

    @Test
    void 실습용_취약점_IDOR_남의_계좌를_보고_계좌_비밀번호를_맞히면_이체할_수_있다() throws Exception {
        mvc.perform(get("/accounts/" + bob.getId()).with(user("alice"))).andExpect(status().isOk())
                .andExpect(content().string(containsString(bob.getAccountNumber())));

        // 계좌 비밀번호를 여러 번 틀려도 잠기지 않는다
        for (int i = 0; i < 20; i++) {
            post("alice", "/transfer", "fromAccount", bob.getAccountNumber(), "toAccount", alice.getAccountNumber(),
                    "amount", "1000", "pin", "00%02d".formatted(i)).andExpect(status().isOk());
        }
        transfer("alice", bob.getAccountNumber(), alice.getAccountNumber(), "1000").andExpect(redirectedUrl("/receipt"));
        assertThat(balance(bob)).isEqualTo(999_000);
    }

    @Test
    void 실습용_취약점_SQL_Injection_검색어로_조회_조건을_바꿀_수_있다() {
        // alice의 계좌에는 거래가 1건뿐이지만 모든 계좌의 거래가 나온다
        assertThat(transactions.search(alice.getId(), "' OR 1=1 --")).hasSize(2);
    }
}
