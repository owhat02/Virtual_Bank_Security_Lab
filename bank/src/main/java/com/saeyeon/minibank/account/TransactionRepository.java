package com.saeyeon.minibank.account;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class TransactionRepository {
    public record Entry(String createdAt, String type, long amount, long balanceAfter, String counterparty, String memo) {}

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
                + " CASE type WHEN 'DEPOSIT' THEN '입금' WHEN 'TRANSFER_IN' THEN '이체 입금' ELSE '이체 출금' END AS type,"
                + " amount, balance_after, counterparty, memo FROM transactions"
                + " WHERE account_id = " + accountId + " AND memo LIKE '%" + keyword + "%' ORDER BY id DESC";
        return jdbc.query(sql, (rs, i) -> new Entry(rs.getString("created_at"), rs.getString("type"),
                rs.getLong("amount"), rs.getLong("balance_after"), rs.getString("counterparty"), rs.getString("memo")));
    }
}
