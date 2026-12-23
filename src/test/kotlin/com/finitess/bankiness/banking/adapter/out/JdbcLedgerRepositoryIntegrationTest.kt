package com.finitess.bankiness.banking.adapter.out

import com.finitess.bankiness.IntegrationTest
import com.finitess.bankiness.banking.application.port.out.AccountRepository
import com.finitess.bankiness.banking.application.port.out.LedgerRepository
import com.finitess.bankiness.banking.domain.Account
import com.finitess.bankiness.banking.domain.AccountNumber
import com.finitess.bankiness.banking.domain.AccountState
import com.finitess.bankiness.banking.domain.Direction
import com.finitess.bankiness.banking.domain.LedgerEntry
import com.finitess.bankiness.banking.domain.LedgerTransaction
import com.finitess.bankiness.banking.domain.Money
import com.finitess.bankiness.banking.domain.TransactionType
import com.finitess.bankiness.shared.UuidV7
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@IntegrationTest
@Transactional
class JdbcLedgerRepositoryIntegrationTest(
    @Autowired private val ledger: LedgerRepository,
    @Autowired private val accounts: AccountRepository,
    @Autowired private val transactions: TransactionTemplate,
    @Autowired private val jdbc: JdbcClient,
) {
    private val alice = AccountNumber("AAAAAAAA")
    private val bob = AccountNumber("BBBBBBBB")
    private val now = Instant.now().truncatedTo(ChronoUnit.MICROS)

    @BeforeEach
    fun openAccounts() {
        accounts.insert(Account(alice, AccountState.OPEN, Money.ZERO))
        accounts.insert(Account(bob, AccountState.OPEN, Money.ZERO))
    }

    @Test
    fun `a deposit and a transfer are in the history, newest first, with the counterparty`() {
        val deposit = deposit(alice, 100, balanceAfter = 100)
        val transfer = transfer(alice, bob, 30, fromBalanceAfter = 70, toBalanceAfter = 30)
        ledger.append(deposit)
        ledger.append(transfer)

        val history = ledger.history(alice, limit = 10, before = null)

        assertEquals(listOf(transfer.debit.id, deposit.credit.id), history.map { it.id })
        val newest = history[0]
        assertEquals(TransactionType.TRANSFER, newest.type)
        assertEquals(Direction.DEBIT, newest.direction)
        assertEquals(bob, newest.counterparty)
        assertEquals(Money(30), newest.amount)
        assertEquals(Money(70), newest.balanceAfter)
        assertEquals(transfer.id, newest.transactionId)
        assertEquals(now, newest.createdAt)
        assertEquals(AccountNumber.EXTERNAL_CASH, history[1].counterparty)
        assertEquals(Direction.CREDIT, ledger.history(bob, 10, null).single().direction)
    }

    @Test
    fun `history is paged with the id of the last entry`() {
        val credits = (1..5).map { deposit(alice, 10, balanceAfter = it * 10L).also(ledger::append).credit.id }

        val first = ledger.history(alice, limit = 2, before = null)
        val second = ledger.history(alice, limit = 2, before = first.last().id)
        val third = ledger.history(alice, limit = 2, before = second.last().id)

        assertEquals(credits.reversed(), buildList {
            addAll(first)
            addAll(second)
            addAll(third)
        }.map { it.id })
        assertEquals(1, third.size)
    }

    @Test
    fun `the ledger refuses a second debit for the same transaction`() {
        val transaction = deposit(alice, 10, balanceAfter = 10)
        ledger.append(transaction)
        assertFailsWith<DataIntegrityViolationException> { ledger.append(transaction) }
    }

    @Test
    fun `the database refuses an amount that is not positive`() {
        ledger.append(deposit(alice, 10, balanceAfter = 10))
        assertFailsWith<DataIntegrityViolationException> { jdbc.sql("UPDATE ledger_entry SET amount = 0").update() }
    }

    @Test
    fun `a withdrawal debits the account and credits external cash`() {
        val withdrawal = LedgerTransaction(
            UuidV7.next(), TransactionType.WITHDRAWAL, now,
            debit = LedgerEntry(UuidV7.next(), alice, Direction.DEBIT, Money(40), Money(60)),
            credit = LedgerEntry(UuidV7.next(), AccountNumber.EXTERNAL_CASH, Direction.CREDIT, Money(40), null),
        )
        ledger.append(withdrawal)

        val entry = ledger.history(alice, limit = 10, before = null).single()
        assertEquals(TransactionType.WITHDRAWAL, entry.type)
        assertEquals(Direction.DEBIT, entry.direction)
        assertEquals(AccountNumber.EXTERNAL_CASH, entry.counterparty)
        assertEquals(Money(60), entry.balanceAfter)
        val rows = jdbc.sql("SELECT count(*) FROM ledger_entry WHERE transaction_id = :id")
            .param("id", withdrawal.id).query(Int::class.java).single()
        assertEquals(2, rows)
    }

    @Test
    fun `history contains only the entries of the given account`() {
        ledger.append(deposit(alice, 10, balanceAfter = 10))

        assertEquals(emptyList(), ledger.history(bob, limit = 10, before = null))
    }

    @Test
    fun `the ledger refuses an account that does not exist`() {
        val unknown = AccountNumber("CCCCCCCC")
        assertFailsWith<DataIntegrityViolationException> { ledger.append(deposit(unknown, 10, balanceAfter = 10)) }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED) // needs two connections, so the accounts are committed
    fun `deposits to different accounts do not wait for each other`() {
        try {
            transactions.executeWithoutResult { first ->
                first.setRollbackOnly()
                ledger.append(deposit(alice, 10, balanceAfter = 10))
                CompletableFuture.runAsync {
                    transactions.executeWithoutResult { second ->
                        second.setRollbackOnly()
                        ledger.append(deposit(bob, 10, balanceAfter = 10))
                    }
                }.get(5, TimeUnit.SECONDS)
            }
        } finally {
            jdbc.sql("DELETE FROM account WHERE account_number IN ('AAAAAAAA', 'BBBBBBBB')").update()
        }
    }

    private fun deposit(account: AccountNumber, amount: Long, balanceAfter: Long) = LedgerTransaction(
        UuidV7.next(), TransactionType.DEPOSIT, now,
        debit = LedgerEntry(UuidV7.next(), AccountNumber.EXTERNAL_CASH, Direction.DEBIT, Money(amount), null),
        credit = LedgerEntry(UuidV7.next(), account, Direction.CREDIT, Money(amount), Money(balanceAfter)),
    )

    private fun transfer(
        from: AccountNumber,
        to: AccountNumber,
        amount: Long,
        fromBalanceAfter: Long,
        toBalanceAfter: Long,
    ) =
        LedgerTransaction(
            UuidV7.next(), TransactionType.TRANSFER, now,
            debit = LedgerEntry(UuidV7.next(), from, Direction.DEBIT, Money(amount), Money(fromBalanceAfter)),
            credit = LedgerEntry(UuidV7.next(), to, Direction.CREDIT, Money(amount), Money(toBalanceAfter)),
        )
}
