package com.saeyeon.minibank.account;

import com.saeyeon.minibank.member.Member;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

@Entity
@Table(name = "accounts")
public class Account {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String accountNumber;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id")
    private Member member;
    /** 원 단위. 소수 오차가 없도록 정수로 다룬다. */
    private long balance;
    private String alias;
    /** 계좌 비밀번호 4자리의 BCrypt 해시. */
    private String pinHash;
    /** 거래 기록이 남아야 하므로 해지해도 행을 지우지 않고 해지 시각만 적는다. */
    private OffsetDateTime closedAt;

    protected Account() {}

    public Account(String accountNumber, Member member, String alias, String pinHash) {
        this.accountNumber = accountNumber;
        this.member = member;
        this.alias = alias;
        this.pinHash = pinHash;
    }

    void deposit(long amount) {
        balance += amount;
    }

    void withdraw(long amount) {
        if (balance < amount) throw new BankingException("잔액이 부족합니다.");
        balance -= amount;
    }

    void changePin(String newPinHash) {
        pinHash = newPinHash;
    }

    void close() {
        if (balance != 0) throw new BankingException("잔액을 모두 옮긴 뒤 해지할 수 있습니다.");
        closedAt = OffsetDateTime.now();
    }

    public Long getId() { return id; }
    public String getAccountNumber() { return accountNumber; }
    public Member getMember() { return member; }
    public long getBalance() { return balance; }
    public String getAlias() { return alias; }
    public String getPinHash() { return pinHash; }
    public boolean isClosed() { return closedAt != null; }
}
