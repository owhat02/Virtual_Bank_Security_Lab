package com.saeyeon.minibank;

import com.saeyeon.minibank.account.Account;
import com.saeyeon.minibank.account.AccountRepository;
import com.saeyeon.minibank.account.AccountService;
import com.saeyeon.minibank.account.TransactionRepository;
import com.saeyeon.minibank.account.TransferException;
import com.saeyeon.minibank.member.Member;
import com.saeyeon.minibank.member.MemberRepository;
import com.saeyeon.minibank.member.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=${TEST_DB_URL:jdbc:postgresql://localhost:5433/minibank_test}", "bank.staff-password="})
class BankTest {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired MemberRepository members;
    @Autowired AccountRepository accounts;
    @Autowired AccountService accountService;
    @Autowired TransactionRepository transactions;
    MockMvc mvc;
    Account alice;
    Account bob;

    @BeforeEach
    void setUp() {
        jdbc.execute("TRUNCATE members RESTART IDENTITY CASCADE");
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        members.save(new Member("alice", "x", "앨리스", Role.CUSTOMER));
        members.save(new Member("bob", "x", "밥", Role.CUSTOMER));
        alice = accountService.open("alice");
        bob = accountService.open("bob");
    }

    private long balance(Account account) {
        return accounts.findById(account.getId()).orElseThrow().getBalance();
    }

    /** 원장의 입금 합계에서 출금 합계를 뺀 값. */
    private long ledger(Account account) {
        return jdbc.queryForObject("""
                SELECT sum(CASE type WHEN 'TRANSFER_OUT' THEN -amount ELSE amount END) FROM transactions WHERE account_id = ?
                """, Long.class, account.getId());
    }

    private ResultActions transfer(String loginId, String from, String to, String amount) throws Exception {
        return mvc.perform(post("/transfer").with(user(loginId)).with(csrf())
                .param("fromAccount", from).param("toAccount", to).param("amount", amount).param("memo", "점심값"));
    }

    @Test
    void 계좌를_개설하면_가상_돈이_원장과_함께_기록된다() throws Exception {
        mvc.perform(post("/accounts").with(user("alice")).with(csrf())).andExpect(status().is3xxRedirection());

        List<Account> mine = accounts.findByMemberLoginIdOrderById("alice");
        assertThat(mine).hasSize(2);
        assertThat(mine.get(1).getAccountNumber()).matches("9000-\\d{4}-\\d{4}").isNotEqualTo(alice.getAccountNumber());
        assertThat(balance(mine.get(1))).isEqualTo(1_000_000).isEqualTo(ledger(mine.get(1)));
    }

    @Test
    void 이체하면_양쪽_잔액과_거래내역이_바뀐다() throws Exception {
        transfer("alice", alice.getAccountNumber(), bob.getAccountNumber(), "300000").andExpect(redirectedUrl("/?transferred"));

        assertThat(balance(alice)).isEqualTo(700_000).isEqualTo(ledger(alice));
        assertThat(balance(bob)).isEqualTo(1_300_000).isEqualTo(ledger(bob));
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT transfer_id) FROM transactions", Integer.class)).isEqualTo(1);
        mvc.perform(get("/accounts/" + bob.getId()).with(user("bob"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("1,300,000원")))
                .andExpect(content().string(containsString("이체 입금")));
    }

    @Test
    void 메모로_거래를_검색한다() {
        accountService.transfer(alice.getAccountNumber(), bob.getAccountNumber(), 1000, "점심값");
        accountService.transfer(alice.getAccountNumber(), bob.getAccountNumber(), 2000, "책값");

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
        assertThatThrownBy(() -> accountService.transfer(alice.getAccountNumber(), "9000-9999-9999", 1000, ""))
                .isInstanceOf(TransferException.class).hasMessageContaining("받는 계좌");
        assertThatThrownBy(() -> accountService.transfer(alice.getAccountNumber(), alice.getAccountNumber(), 1000, ""))
                .isInstanceOf(TransferException.class).hasMessageContaining("같은 계좌");
        assertThat(balance(alice)).isEqualTo(1_000_000);
    }

    @Test
    void 동시에_이체해도_잔액보다_많이_나가지_않는다() throws Exception {
        // 100만 원에서 10만 원씩 20번: 10번만 성공해야 한다
        List<Runnable> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tasks.add(() -> accountService.transfer(alice.getAccountNumber(), bob.getAccountNumber(), 100_000, ""));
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
            tasks.add(() -> accountService.transfer(from.getAccountNumber(), to.getAccountNumber(), 1000, ""));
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
                    } catch (TransferException exception) {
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
    void 실습용_취약점_IDOR_남의_계좌를_보고_남의_돈을_이체할_수_있다() throws Exception {
        mvc.perform(get("/accounts/" + bob.getId()).with(user("alice"))).andExpect(status().isOk())
                .andExpect(content().string(containsString(bob.getAccountNumber())));

        transfer("alice", bob.getAccountNumber(), alice.getAccountNumber(), "1000").andExpect(redirectedUrl("/?transferred"));
        assertThat(balance(bob)).isEqualTo(999_000);
    }

    @Test
    void 실습용_취약점_SQL_Injection_검색어로_조회_조건을_바꿀_수_있다() {
        // alice의 계좌에는 거래가 1건뿐이지만 모든 계좌의 거래가 나온다
        assertThat(transactions.search(alice.getId(), "' OR 1=1 --")).hasSize(2);
    }
}
