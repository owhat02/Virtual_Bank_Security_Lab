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

    protected Account() {}

    public Account(String accountNumber, Member member, long balance) {
        this.accountNumber = accountNumber;
        this.member = member;
        this.balance = balance;
    }

    void deposit(long amount) {
        balance += amount;
    }

    void withdraw(long amount) {
        if (balance < amount) throw new TransferException("잔액이 부족합니다.");
        balance -= amount;
    }

    public Long getId() { return id; }
    public String getAccountNumber() { return accountNumber; }
    public Member getMember() { return member; }
    public long getBalance() { return balance; }
}
