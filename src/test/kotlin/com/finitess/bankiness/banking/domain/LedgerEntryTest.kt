package com.finitess.bankiness.banking.domain

import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.test.assertFailsWith

class LedgerEntryTest {

    private val alice = AccountNumber("AAAAAAAA")
    private val cash = AccountNumber.EXTERNAL_CASH

    @Test
    fun `an entry moves between 1 and 100,000,000 minor units`() {
        assertFailsWith<IllegalArgumentException> { entry(alice, Direction.CREDIT, 0, 0) }
        assertFailsWith<IllegalArgumentException> { entry(alice, Direction.CREDIT, 100_000_001, 100_000_001) }
        entry(alice, Direction.CREDIT, 1, 1)
        entry(alice, Direction.CREDIT, 100_000_000, 100_000_000)
    }

    @Test
    fun `only external cash has no balance after an entry`() {
        assertFailsWith<IllegalArgumentException> { LedgerEntry(id(), alice, Direction.CREDIT, Money(1), null) }
        assertFailsWith<IllegalArgumentException> { LedgerEntry(id(), cash, Direction.DEBIT, Money(1), Money(1)) }
    }

    private fun id() = UUID.randomUUID()

    private fun entry(account: AccountNumber, direction: Direction, amount: Long, after: Long) =
        LedgerEntry(id(), account, direction, Money(amount), if (account.isExternalCash) null else Money(after))
}
