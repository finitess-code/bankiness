package com.finitess.bankiness.banking.domain

import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID
import kotlin.test.assertFailsWith

class LedgerTransactionTest {

    private val alice = AccountNumber("AAAAAAAA")
    private val bob = AccountNumber("BBBBBBBB")

    @Test
    fun `a transaction has one debit and one credit of the same amount for different accounts`() {
        val debit = entry(alice, Direction.DEBIT, 5, 0)
        val credit = entry(bob, Direction.CREDIT, 5, 5)
        transaction(debit, credit)

        assertFailsWith<IllegalArgumentException> { transaction(credit, credit) }
        assertFailsWith<IllegalArgumentException> { transaction(debit, debit) }
        assertFailsWith<IllegalArgumentException> { transaction(debit, entry(alice, Direction.CREDIT, 5, 5)) }
        assertFailsWith<IllegalArgumentException> { transaction(debit, entry(bob, Direction.CREDIT, 6, 6)) }
    }

    private fun id() = UUID.randomUUID()

    private fun entry(account: AccountNumber, direction: Direction, amount: Long, after: Long) =
        LedgerEntry(id(), account, direction, Money(amount), if (account.isExternalCash) null else Money(after))

    private fun transaction(debit: LedgerEntry, credit: LedgerEntry) =
        LedgerTransaction(id(), TransactionType.TRANSFER, Instant.now(), debit, credit)
}
