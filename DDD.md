# DDD exercise

## Bounded context

- **Banking**: accounts, balances, money movements and their history. One context, because the balances and the
  ledger must always agree and change in one transaction.

Banking publishes FundsDeposited, FundsWithdrawn and FundsTransferred for other systems. It does not know who consumes
them.

## Event Storming

### Commands and events

| Command       | Event (what happened) | Rejected when                                                      |
|---------------|-----------------------|--------------------------------------------------------------------|
| OpenAccount   | AccountOpened         | never (the system generates the account number)                    |
| CloseAccount  | AccountClosed         | balance is not zero                                                |
| DepositFunds  | FundsDeposited        | balance would overflow                                             |
| WithdrawFunds | FundsWithdrawn        | balance is insufficient                                            |
| TransferFunds | FundsTransferred      | same account, insufficient source balance, or destination overflow |

Rules are checked in this order, and the first one that fails is reported:

1. invalid request: malformed account number, amount outside 1 to 100,000,000 minor units (1,000,000 coins),
   or a transfer to the same account
2. an account it names does not exist (source first, then destination); this includes the external cash number
3. an account it names is closed (source first, then destination)
4. insufficient funds, or a non-zero balance on close
5. the balance would overflow

### Queries

- Balance
- Transaction history

## Glossary

- **Account**: a record of what a customer holds, identified by an account number
- **Account number**: 8 random characters from A-Z, a-z and 0-9, case-sensitive; `00000000` is reserved
- **Open / Closed**: account state; only an open account accepts money commands
- **Minor unit**: the smallest unit of currency (coin)
- **Balance**: money currently held in an account, in minor units, zero or more
- **Amount**: money moved by a command, in minor units, greater than zero and at most 100,000,000 (1,000,000 coins)
- **Ledger transaction**: the record of one money movement, made of two ledger entries
- **Ledger entry**: one side of a movement: a debit or a credit of one account, with the balance after it
- **External cash**: the reserved account `00000000` on the other side of deposits and withdrawals; it is not a customer
  account: it has no balance and accepts no commands, and is assumed to always have enough money
- **Debit**: the side of a movement that decreases a customer balance
- **Credit**: the side of a movement that increases a customer balance
- **Deposit / Withdrawal**: money entering / leaving the bank
- **Transfer**: a debit of the source account and a credit of the destination account

## Building blocks

Aggregates

- Account (account number, state, balance)
    - open(), close(), credit(amount), debit(amount)
- LedgerTransaction (ID, type, time, a debit entry and a credit entry)
    - entry: account number, debit or credit, amount, balance after

Value objects

- AccountNumber
- AccountState (Open/Closed)
- Money

Domain service

- Transfer (moves money between two accounts)
    - deliberately changes two Account aggregates and records the movement in one transaction, which
      breaks the usual one-aggregate-per-transaction rule; accounts are always processed in ascending account number
      order (natural String order) so concurrent transfers cannot deadlock

Domain events

- AccountOpened, AccountClosed, FundsDeposited, FundsWithdrawn, FundsTransferred
- only the three Funds events are published; each has an event ID, which is the ID of its ledger transaction

## Invariants

- a balance is never negative
- every ledger transaction has one debit entry and one credit entry, for different accounts and the same amount
- ledger transactions are never edited or deleted
- every ledger entry belongs to an existing account, a customer account or external cash
- a customer account's balance equals its credits minus its debits, and the balance after its latest entry
- every money movement is eventually published at least once, always with the same event ID
- external cash never rejects a movement for lack of funds
