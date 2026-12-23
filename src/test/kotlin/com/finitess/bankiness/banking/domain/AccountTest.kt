package com.finitess.bankiness.banking.domain

import org.junit.jupiter.api.Test
import kotlin.test.assertFailsWith

class AccountTest {

    private val alice = AccountNumber("AAAAAAAA")
    private val cash = AccountNumber.EXTERNAL_CASH

    @Test
    fun `an account cannot be external cash`() {
        assertFailsWith<IllegalArgumentException> { Account(cash, AccountState.OPEN, Money.ZERO) }
        Account(alice, AccountState.OPEN, Money.ZERO)
    }
}
