package com.finitess.bankiness.banking.domain

import org.jmolecules.ddd.annotation.AggregateRoot
import org.jmolecules.ddd.annotation.ValueObject

@ValueObject
enum class AccountState { OPEN, CLOSED }

@AggregateRoot
data class Account(
    val number: AccountNumber,
    val state: AccountState,
    val balance: Money,
) {
    init {
        require(!number.isExternalCash) { "External cash is not an account" }
    }
}
