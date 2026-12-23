-- Outbox for events published to Kafka. Shared technical table.
-- Rows are published in sequence_number order and deleted once the broker has acknowledged them.

CREATE TABLE outbox
(
    sequence_number BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id        UUID        NOT NULL UNIQUE,
    event_type      VARCHAR(50) NOT NULL,
    message_key     VARCHAR(8)  NOT NULL,
    payload         JSONB       NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
