package com.finitess.bankiness.banking.domain

import org.jmolecules.ddd.annotation.ValueObject

@ValueObject
data class AccountNumber(val value: String) : Comparable<AccountNumber> {

    init {
        require(FORMAT.matches(value)) { "Invalid account number" }
    }

    val isExternalCash: Boolean get() = this == EXTERNAL_CASH

    override fun compareTo(other: AccountNumber): Int = value.compareTo(other.value)

    override fun toString(): String = value

    companion object {
        private val FORMAT = Regex("[A-Za-z0-9]{8}")
        val EXTERNAL_CASH = AccountNumber("00000000")
    }
}
