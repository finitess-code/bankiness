package com.finitess.bankiness.banking.domain

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class MoneyTest {

    @Test
    fun `money is never negative`() {
        assertFailsWith<IllegalArgumentException> { Money(-1) }
        assertTrue(Money(2) > Money(1))
        assertEquals("5", Money(5).toString())
        assertEquals(Money(0), Money.ZERO)
    }
}
