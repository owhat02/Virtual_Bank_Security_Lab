CREATE SEQUENCE account_number_seq;

CREATE TABLE accounts (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_number VARCHAR(14) NOT NULL CONSTRAINT uq_accounts_account_number UNIQUE,
    member_id BIGINT NOT NULL REFERENCES members (id),
    balance BIGINT NOT NULL CHECK (balance >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_accounts_member_id ON accounts (member_id);

-- 입출금 원장. 이체 한 건은 같은 transfer_id를 가진 출금 1행과 입금 1행으로 남는다.
CREATE TABLE transactions (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id BIGINT NOT NULL REFERENCES accounts (id),
    type VARCHAR(20) NOT NULL CHECK (type IN ('DEPOSIT', 'TRANSFER_IN', 'TRANSFER_OUT')),
    amount BIGINT NOT NULL CHECK (amount > 0),
    balance_after BIGINT NOT NULL CHECK (balance_after >= 0),
    counterparty VARCHAR(14),
    memo VARCHAR(50) NOT NULL DEFAULT '',
    transfer_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_transactions_account_id ON transactions (account_id, id DESC);
