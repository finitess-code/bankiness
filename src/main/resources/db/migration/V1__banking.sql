-- Banking context: accounts and the double-entry ledger.

CREATE TABLE account
(
    account_number VARCHAR(8)  NOT NULL PRIMARY KEY,
    state          VARCHAR(20) NOT NULL,
    balance        BIGINT,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT account_number_format CHECK (account_number ~ '^[A-Za-z0-9]{8}$'),
    CONSTRAINT account_state_valid CHECK (state IN ('OPEN', 'CLOSED')),
    CONSTRAINT account_balance_not_negative CHECK (balance >= 0),
    -- only external cash has no stored balance
    CONSTRAINT account_balance_present CHECK ((balance IS NULL) = (account_number = '00000000'))
);

-- External cash, the other side of every deposit and withdrawal. Never lock or update this row:
-- all deposits and withdrawals reference it.
INSERT INTO account (account_number, state, balance)
VALUES ('00000000', 'OPEN', NULL);

-- Two rows per money movement, one DEBIT and one CREDIT, sharing transaction_id.
-- Rows are only ever inserted.
CREATE TABLE ledger_entry
(
    id                   UUID        NOT NULL PRIMARY KEY,
    transaction_id       UUID        NOT NULL,
    type                 VARCHAR(20) NOT NULL,
    account_number       VARCHAR(8)  NOT NULL REFERENCES account (account_number),
    counterparty_account VARCHAR(8)  NOT NULL REFERENCES account (account_number),
    direction            VARCHAR(20) NOT NULL,
    amount               BIGINT      NOT NULL,
    balance_after        BIGINT,
    created_at           TIMESTAMPTZ NOT NULL,
    CONSTRAINT ledger_entry_type_valid CHECK (type IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER')),
    CONSTRAINT ledger_entry_direction_valid CHECK (direction IN ('DEBIT', 'CREDIT')),
    CONSTRAINT ledger_entry_amount_positive CHECK (amount > 0),
    CONSTRAINT ledger_entry_different_accounts CHECK (account_number <> counterparty_account),
    -- external cash has no stored balance, every customer account has one
    CONSTRAINT ledger_entry_balance_after CHECK ((balance_after IS NULL) = (account_number = '00000000')
        AND (balance_after IS NULL OR balance_after >= 0)),
    -- one debit and one credit per transaction
    CONSTRAINT ledger_entry_one_per_direction UNIQUE (transaction_id, direction)
);

-- account history, newest first
CREATE INDEX ledger_entry_account_id ON ledger_entry (account_number, id);
