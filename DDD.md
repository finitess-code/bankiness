# DDD exercise

## Bounded contexts (proposed)

- **Accounts**: account lifecycle and balances
- **Ledger**: money movements and their history
- **Notifications**: telling account holders that money moved

Ledger depends on Accounts: it asks Accounts to debit or credit, and records the movement. Accounts does not
know about Ledger. Both change together or not at all.

Notifications reacts to Ledger's FundsTransferred event. It is updated later, and neither of the other contexts
knows about it.

## Event Storming

### Commands and events

| Command       | Event (what happened) | Rejected when                                                      |
|---------------|-----------------------|--------------------------------------------------------------------|
| OpenAccount   | AccountOpened         | never (the system generates the account number)                    |
| CloseAccount  | AccountClosed         | balance is not zero                                                |
| DepositFunds  | FundsDeposited        | balance would overflow                                             |
| WithdrawFunds | FundsWithdrawn        | balance is insufficient                                            |
| TransferFunds | FundsTransferred      | same account, insufficient source balance, or destination overflow |

Also rejected:

- any command except OpenAccount, when an account it names does not exist or is closed
- any money command, when the amount is zero or negative

### Policies

- whenever FundsTransferred, notify the source account and the destination account

### Queries

- Balance
- Transaction history

## Glossary

- **Account**: a record of what a customer holds, identified by an account number
- **Account number**: 8 random characters from A-Z, a-z and 0-9, case-sensitive
- **Open / Closed**: account state; only an open account accepts money commands
- **Minor unit**: the smallest unit of currency (coin)
- **Balance**: money currently held in an account, in minor units, zero or more
- **Amount**: money moved by a command, in minor units, greater than zero
- **Ledger transaction**: the record of one money movement: an amount, a debited account and a credited account
- **External cash**: the system account on the other side of deposits and withdrawals
- **Debit**: the side of a movement that decreases a customer balance
- **Credit**: the side of a movement that increases a customer balance
- **Deposit / Withdrawal**: money entering / leaving the bank
- **Transfer**: a debit of the source account and a credit of the destination account
- **Notification**: a message to one account about a transfer it took part in

## Building blocks

Aggregates

- Account (account number, state, balance)
    - open(), close(), credit(amount), debit(amount)
- LedgerTransaction (ID, type, time, debit account, credit account, amount)
- Notification (event ID, account number, direction: sent/received, amount, time)

Value objects

- AccountNumber
- AccountState (Open/Closed)
- Money

Domain service

- Transfer (moves money between two accounts)

Domain events

- AccountOpened, AccountClosed, FundsDeposited, FundsWithdrawn, FundsTransferred

## Invariants

- a balance is never negative
- every ledger transaction debits one account and credits a different one by the same amount
- ledger transactions are never edited or deleted
- an account's balance equals its credits minus its debits
- every transfer eventually produces exactly one notification for each of its two accounts
