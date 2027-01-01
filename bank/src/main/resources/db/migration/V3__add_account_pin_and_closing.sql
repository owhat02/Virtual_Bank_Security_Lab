-- V2에서 만든 계좌는 비밀번호가 없다. 계좌 관리에서 비밀번호를 정해야 거래할 수 있다.
ALTER TABLE accounts
    ADD COLUMN alias VARCHAR(20) NOT NULL DEFAULT '입출금통장',
    ADD COLUMN pin_hash VARCHAR(100),
    ADD COLUMN closed_at TIMESTAMPTZ,
    ADD CONSTRAINT ck_accounts_closed_empty CHECK (closed_at IS NULL OR balance = 0);

ALTER TABLE transactions DROP CONSTRAINT transactions_type_check;
ALTER TABLE transactions ADD CONSTRAINT transactions_type_check
    CHECK (type IN ('DEPOSIT', 'WITHDRAW', 'TRANSFER_IN', 'TRANSFER_OUT'));
