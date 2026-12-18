# Bankiness: Product Requirements Document

Status: draft. The domain model and its language are in [DDD.md](DDD.md).

## 1. Overview

A simple bank that keeps accounts and moves money between them. The main goal is a correct double-entry ledger.

## 2. Requirements

### Functional

1. Open and close an account.
2. Deposit and withdraw money. It appears from and disappears to outside the system.
3. Transfer money between two existing accounts.
4. View an account's balance and transaction history.
5. Notify both accounts of a transfer. Sending a notification means storing it and writing a log line.

Business rules and rejections are defined in [DDD.md](DDD.md).

### Quality

- **Correctness:** balances and the ledger stay consistent under concurrent requests.
- **Exactly-once effect:** a retried request does not move money twice.
- **Auditability:** every money movement is traceable in the ledger.
- **Observability:** logs, metrics and traces are available for the running app.

### Out of scope

FX and multiple currencies, authentication and authorization, KYC and compliance,
reconciliation with other banks, holds, overdrafts, interest, fees, fraud detection.

## 3. Technical proposal

### Stack

- Kotlin on Java 25, Spring Boot 4.2
- PostgreSQL with Flyway
- JDBC through `JdbcClient` with hand-written SQL. No JPA, Hibernate or generated queries.
- Kafka through Spring Cloud Stream, for publishing events from an outbox
- jMolecules annotations for DDD and Hexagonal architecture, verified by jMolecules ArchUnit rules
- OpenTelemetry to Grafana LGTM

Local infrastructure is in `docker-compose.yml`.

### Shape

One executable and one database schema.

Three top-level packages, matching the bounded contexts in [DDD.md](DDD.md). Spring Modulith is not used for now.

| Package        | Owns                                   | Commands                    |
|----------------|----------------------------------------|-----------------------------|
| `account`      | account table, lifecycle, balances     | open, close                 |
| `ledger`       | ledger table, money movements, history | deposit, withdraw, transfer |
| `notification` | notification table                     | none, reacts to events      |

- `ledger` calls the public API of `account`, never the other way round.
- The call is synchronous and in the same database transaction.
- `notification` learns about transfers only from Kafka messages.
- ArchUnit rules enforce the dependency directions.
- Idempotency handling and the outbox relay are shared technical code, not domain packages.

Each domain package is hexagonal: `domain`, `application` (ports), `adapter/in` (HTTP, Kafka), `adapter/out`
(PostgreSQL, outbox).

### API

API-first: an OpenAPI specification is written first, and the server interfaces are generated from it.

Commands are synchronous. The response carries the final result:

| Result                                   | Response                   |
|------------------------------------------|----------------------------|
| Success                                  | `200`, or `201` on open    |
| Invalid request                          | `400`                      |
| Business rejection                       | `422`                      |
| Key reused with a different request      | `409`                      |
| Temporary failure, such as database down | `503`, retry with same key |

### Ledger

One append-only table, one row per money movement:

`id, type, debit_account, credit_account, amount, created_at, reverses_id`

- Every row names both sides, so debits and credits are equal by construction.
- External cash is a reserved account number (`00000000`) with no stored balance.
- An account balance is stored and updated in the same database transaction as the ledger row.
- Corrections are new rows that reverse earlier ones.

### Concurrency

No explicit `SELECT ... FOR UPDATE`. Balances change through conditional updates, for example:

```sql
UPDATE account SET balance = balance - :amount
WHERE number = :number AND state = 'OPEN' AND balance >= :amount
```

- Zero updated rows means a rejection. Credits and closing use conditions of the same kind.
- A transfer updates the two accounts in account number order to avoid deadlocks.
- If the second update is rejected, the first is rolled back to a savepoint and the rejection is still stored.

The updates still take row locks briefly.

### Exactly-once processing

- The client sends an idempotency key with every command and reuses it after a timeout or `503`.
- The server claims the key, changes state and stores the response in one database transaction.
- A unique constraint on the key makes a concurrent duplicate wait for the first request.
- A repeated key returns the stored response, including a business rejection.
- A technical failure rolls back everything, including the key.
- Keys are kept forever.

### Outbox and notifications

- A transfer writes the balances, the ledger row and a `FundsTransferred` outbox row in one database transaction.
- The message format is a shared contract, so `notification` does not depend on `ledger` classes.
- A relay publishes unsent rows to Kafka, keyed by source account, and marks them sent after Kafka confirms.
- Several instances can relay at once using `FOR UPDATE SKIP LOCKED`. Ordering is then not guaranteed.
- Delivery is at least once. A unique constraint on event ID and account prevents duplicate notifications.
- If Kafka is down, transfers still succeed and events wait in the outbox.
- Messages that can never be processed go to a dead-letter topic. Temporary failures are retried.

### Account numbers

8 random base62 characters, with a unique constraint and a retry on collision.

### Testing

- Integration tests with Testcontainers.
- Architecture tests with jMolecules ArchUnit.
- Concurrency tests for transfers on the same accounts.
- Outbox tests: Kafka unavailable, redelivered messages, and two running instances.
- A check that balances match the ledger.

### Load and stress tests

The goal is a recorded baseline. No targets are set before it exists. Gatling is proposed.

| Scenario        | What it shows                                   |
|-----------------|-------------------------------------------------|
| Steady mix      | normal throughput and latency                   |
| Hot account     | contention when most transfers share an account |
| Duplicates      | resent keys have no extra effect                |
| History reads   | read latency as the ledger grows                |
| Kafka outage    | the outbox fills, then drains without loss      |
| Ramp to failure | the breaking point and recovery                 |

Record: throughput, p95 and p99 latency, notification lag, errors, and the hardware and settings used. Run the balance
check after every run.

## 4. Bounded contexts and later splitting

No split is planned now. Options, if one is needed:

1. **Stay a modular monolith.** Recommended for this exercise.
2. **Split `notification`:** the cheapest split, since it only depends on published events.
3. **Split `account` from `ledger`:** the most expensive. One database transaction becomes a saga, and balances
   and the ledger are only eventually consistent.
