package com.saeyeon.minibank.account;

import com.saeyeon.minibank.member.Member;
import com.saeyeon.minibank.member.MemberRepository;
import com.saeyeon.minibank.member.MemberService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * 본인 확인은 두 가지다. 돈이 움직이는 거래는 계좌 비밀번호, 계좌 자체를 바꾸는 일은 로그인 비밀번호를 확인한다.
 * [실습용 취약점] 계좌 비밀번호를 틀린 횟수를 세지 않는다. 4자리라서 1만 번 안에 맞힐 수 있다.
 */
@Service
public class AccountService {
    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final MemberRepository members;
    private final MemberService memberService;
    private final PasswordEncoder passwordEncoder;

    public AccountService(AccountRepository accounts, TransactionRepository transactions, MemberRepository members,
                          MemberService memberService, PasswordEncoder passwordEncoder) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.members = members;
        this.memberService = memberService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public Account open(String loginId, String password, String alias, String pin) {
        checkPassword(loginId, password);
        Member member = members.findByLoginId(loginId).orElseThrow();
        long sequence = accounts.nextAccountSequence();
        String number = "9000-%04d-%04d".formatted(sequence / 10_000, sequence % 10_000);
        return accounts.save(new Account(number, member, alias.strip(), passwordEncoder.encode(pin)));
    }

    /** 가상 ATM 입금. 외부에서 현금이 들어온 것으로 본다. 거래 후 잔액을 돌려준다. */
    @Transactional
    public long deposit(String loginId, String number, long amount, String pin) {
        Account account = lockOwned(loginId, number);
        checkAmount(amount);
        checkPin(account, pin);
        account.deposit(amount);
        transactions.record(account, "DEPOSIT", amount, null, "ATM 입금", null);
        return account.getBalance();
    }

    @Transactional
    public long withdraw(String loginId, String number, long amount, String pin) {
        Account account = lockOwned(loginId, number);
        checkAmount(amount);
        checkPin(account, pin);
        account.withdraw(amount);
        transactions.record(account, "WITHDRAW", amount, null, "ATM 출금", null);
        return account.getBalance();
    }

    /** 보내기 전에 받는 사람 이름을 보여 주기 위해 받는 계좌를 찾는다. */
    public Account recipient(String fromNumber, String toNumber) {
        if (fromNumber.equals(toNumber)) throw new BankingException("같은 계좌로는 송금할 수 없습니다.");
        return accounts.findOpenWithMember(toNumber)
                .orElseThrow(() -> new BankingException("받는 계좌를 찾을 수 없습니다."));
    }

    /**
     * 출금, 입금, 원장 2행을 한 트랜잭션으로 묶는다. 하나라도 실패하면 모두 취소된다.
     * [실습용 취약점] IDOR, v1.2에서 수정 예정. 출금 계좌가 로그인한 사람의 것인지 확인하지 않는다.
     * 남의 계좌도 계좌 비밀번호만 맞으면 출금된다.
     */
    @Transactional
    public long transfer(String fromNumber, String toNumber, long amount, String memo, String pin) {
        checkAmount(amount);
        if (fromNumber.equals(toNumber)) throw new BankingException("같은 계좌로는 송금할 수 없습니다.");
        List<Account> locked = accounts.lockByAccountNumbers(List.of(fromNumber, toNumber));
        Account from = find(locked, fromNumber, "출금 계좌를 찾을 수 없습니다.");
        Account to = find(locked, toNumber, "받는 계좌를 찾을 수 없습니다.");
        checkPin(from, pin);

        from.withdraw(amount);
        to.deposit(amount);
        UUID transferId = UUID.randomUUID();
        transactions.record(from, "TRANSFER_OUT", amount, toNumber, memo, transferId);
        transactions.record(to, "TRANSFER_IN", amount, fromNumber, memo, transferId);
        return from.getBalance();
    }

    /** 계좌 비밀번호를 잊었을 때도 쓸 수 있도록 로그인 비밀번호로 확인한다. */
    @Transactional
    public void changePin(String loginId, String number, String password, String newPin) {
        Account account = lockOwned(loginId, number);
        checkPassword(loginId, password);
        account.changePin(passwordEncoder.encode(newPin));
    }

    @Transactional
    public void close(String loginId, String number, String password) {
        Account account = lockOwned(loginId, number);
        checkPassword(loginId, password);
        account.close();
    }

    private Account lockOwned(String loginId, String number) {
        return accounts.lockByAccountNumbers(List.of(number)).stream()
                .filter(account -> account.getMember().getLoginId().equals(loginId)).findFirst()
                .orElseThrow(() -> new BankingException("내 계좌를 찾을 수 없습니다."));
    }

    private void checkPin(Account account, String pin) {
        if (account.getPinHash() == null) throw new BankingException("계좌 관리에서 계좌 비밀번호를 먼저 정하세요.");
        if (!passwordEncoder.matches(pin, account.getPinHash())) {
            throw new BankingException("계좌 비밀번호가 올바르지 않습니다.");
        }
    }

    private void checkPassword(String loginId, String password) {
        if (!memberService.passwordMatches(loginId, password)) {
            throw new BankingException("로그인 비밀번호가 올바르지 않습니다.");
        }
    }

    private static void checkAmount(long amount) {
        if (amount <= 0) throw new BankingException("1원 이상 입력하세요.");
    }

    private static Account find(List<Account> locked, String number, String message) {
        return locked.stream().filter(account -> account.getAccountNumber().equals(number)).findFirst()
                .orElseThrow(() -> new BankingException(message));
    }
}
