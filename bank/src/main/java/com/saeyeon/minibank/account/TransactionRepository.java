package com.saeyeon.minibank.account;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class TransactionRepository {
    public record Entry(String createdAt, String type, long amount, long balanceAfter, String counterparty, String memo) {
        public boolean isIncome() { return type.endsWith("입금"); }
    }

    private static final RowMapper<Entry> ENTRY = (rs, i) -> new Entry(rs.getString("created_at"),
            rs.getString("type"), rs.getLong("amount"), rs.getLong("balance_after"),
            rs.getString("counterparty"), rs.getString("memo"));

    private final JdbcTemplate jdbc;

    public TransactionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void record(Account account, String type, long amount, String counterparty, String memo, UUID transferId) {
        jdbc.update("""
                INSERT INTO transactions (account_id, type, amount, balance_after, counterparty, memo, transfer_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, account.getId(), type, amount, account.getBalance(), counterparty, memo, transferId);
    }

    /**
     * [실습용 취약점] SQL Injection, v1.3에서 수정 예정.
     * 검색어를 SQL 문자열에 그대로 이어 붙인다. 안전한 방법은 위 record()처럼 ?로 값을 따로 넘기는 것이다.
     */
    public List<Entry> search(long accountId, String keyword) {
        String sql = "SELECT to_char(created_at AT TIME ZONE 'Asia/Seoul', 'YYYY-MM-DD HH24:MI') AS created_at,"
                + " CASE type WHEN 'DEPOSIT' THEN '입금' WHEN 'WITHDRAW' THEN '출금' WHEN 'TRANSFER_IN' THEN '이체 입금' ELSE '이체 출금' END AS type,"
                + " amount, balance_after, counterparty, memo FROM transactions"
                + " WHERE account_id = " + accountId + " AND memo LIKE '%" + keyword + "%' ORDER BY id DESC";
        return jdbc.query(sql, ENTRY);
    }

    /** 홈 화면의 최근 거래. 내 계좌 전체에서 5건을 가져온다. */
    public List<Entry> recent(String loginId) {
        return jdbc.query("""
                SELECT to_char(t.created_at AT TIME ZONE 'Asia/Seoul', 'YYYY-MM-DD HH24:MI') AS created_at,
                       CASE t.type WHEN 'DEPOSIT' THEN '입금' WHEN 'WITHDRAW' THEN '출금'
                                   WHEN 'TRANSFER_IN' THEN '이체 입금' ELSE '이체 출금' END AS type,
                       t.amount, t.balance_after, t.counterparty, t.memo
                FROM transactions t JOIN accounts a ON a.id = t.account_id JOIN members m ON m.id = a.member_id
                WHERE m.login_id = ? AND a.closed_at IS NULL ORDER BY t.id DESC LIMIT 5
                """, ENTRY, loginId);
    }
}
