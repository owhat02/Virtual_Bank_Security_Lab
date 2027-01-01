package com.saeyeon.minibank.account;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {
    List<Account> findByMemberLoginIdAndClosedAtIsNullOrderById(String loginId);

    @Query("select a from Account a join fetch a.member where a.id = :id")
    Optional<Account> findWithMember(long id);

    @Query("select a from Account a join fetch a.member where a.accountNumber = :number and a.closedAt is null")
    Optional<Account> findOpenWithMember(String number);

    @Query("select a from Account a join fetch a.member order by a.id")
    List<Account> findAllWithMember();

    /** 해지된 계좌는 제외한다. 항상 id 순서로 잠가, 서로에게 동시에 이체해도 교착 상태가 생기지 않게 한다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.accountNumber in :numbers and a.closedAt is null order by a.id")
    List<Account> lockByAccountNumbers(Collection<String> numbers);

    @Query(value = "select nextval('account_number_seq')", nativeQuery = true)
    long nextAccountSequence();
}
