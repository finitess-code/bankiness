-- Idempotency keys. Shared technical table, not owned by a bounded context.
-- The key is inserted first and the response is filled in at the end of the same transaction,
-- so the response columns are nullable while that transaction is open. A committed row always has both.
-- Bodies are jsonb, so two requests that differ only in key order or whitespace count as equal.

CREATE TABLE idempotency
(
    idempotency_key UUID         NOT NULL PRIMARY KEY,
    method          VARCHAR(10)  NOT NULL,
    path            VARCHAR(255) NOT NULL,
    request_body    JSONB        NOT NULL,
    response_status INTEGER,
    response_body   JSONB,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT idempotency_response_complete CHECK ((response_status IS NULL) = (response_body IS NULL))
);
