package com.finitess.bankiness.banking.domain

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccountNumberTest {

    private val alice = AccountNumber("AAAAAAAA")

    @Test
    fun `account numbers are 8 case sensitive letters or digits`() {
        listOf("", "short", "toolong99", "with-dash", "ÄÄÄÄÄÄÄÄ", "AAAA AAA").forEach {
            assertFailsWith<IllegalArgumentException>(it) { AccountNumber(it) }
        }
        assertEquals("abcDEF12", AccountNumber("abcDEF12").toString())
        assertTrue(AccountNumber("00000000").isExternalCash)
        assertFalse(alice.isExternalCash)
    }

    @Test
    fun `account numbers are ordered as plain strings`() {
        val sorted = listOf("b0000000", "B0000000", "10000000", "a0000000").map(::AccountNumber).sorted()
        assertEquals(listOf("10000000", "B0000000", "a0000000", "b0000000"), sorted.map { it.value })
    }
}
