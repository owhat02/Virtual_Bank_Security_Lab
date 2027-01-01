package com.saeyeon.minibank.account;

import com.saeyeon.minibank.member.Member;
import com.saeyeon.minibank.member.MemberRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class AccountService {
    static final long OPENING_BALANCE = 1_000_000;

    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final MemberRepository members;

    public AccountService(AccountRepository accounts, TransactionRepository transactions, MemberRepository members) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.members = members;
    }

    /** 실습용 가상 돈을 넣어 개설한다. 이 돈도 원장에 남겨 원장 합계와 잔액이 항상 같게 한다. */
    @Transactional
    public Account open(String loginId) {
        Member member = members.findByLoginId(loginId).orElseThrow();
        long sequence = accounts.nextAccountSequence();
        String number = "9000-%04d-%04d".formatted(sequence / 10_000, sequence % 10_000);
        Account account = accounts.saveAndFlush(new Account(number, member, OPENING_BALANCE));
        transactions.record(account, "DEPOSIT", OPENING_BALANCE, null, "계좌 개설", null);
        return account;
    }

    /**
     * 출금, 입금, 원장 2행을 한 트랜잭션으로 묶는다. 하나라도 실패하면 모두 취소된다.
     * [실습용 취약점] IDOR, v1.2에서 수정 예정. 출금 계좌가 로그인한 사람의 것인지 확인하지 않는다.
     */
    @Transactional
    public void transfer(String fromNumber, String toNumber, long amount, String memo) {
        if (amount <= 0) throw new TransferException("1원 이상 입력하세요.");
        if (fromNumber.equals(toNumber)) throw new TransferException("같은 계좌로는 이체할 수 없습니다.");
        List<Account> locked = accounts.lockByAccountNumbers(List.of(fromNumber, toNumber));
        Account from = find(locked, fromNumber, "출금 계좌를 찾을 수 없습니다.");
        Account to = find(locked, toNumber, "받는 계좌를 찾을 수 없습니다.");

        from.withdraw(amount);
        to.deposit(amount);
        UUID transferId = UUID.randomUUID();
        transactions.record(from, "TRANSFER_OUT", amount, toNumber, memo, transferId);
        transactions.record(to, "TRANSFER_IN", amount, fromNumber, memo, transferId);
    }

    private static Account find(List<Account> locked, String number, String message) {
        return locked.stream().filter(account -> account.getAccountNumber().equals(number)).findFirst()
                .orElseThrow(() -> new TransferException(message));
    }
}
