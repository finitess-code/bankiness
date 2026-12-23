package com.finitess.bankiness.banking.domain

import org.jmolecules.ddd.annotation.AggregateRoot
import java.time.Instant
import java.util.UUID

enum class TransactionType { DEPOSIT, WITHDRAWAL, TRANSFER }

@AggregateRoot
data class LedgerTransaction(
    val id: UUID,
    val type: TransactionType,
    val createdAt: Instant,
    val debit: LedgerEntry,
    val credit: LedgerEntry,
) {
    init {
        require(debit.direction == Direction.DEBIT) { "The debit entry must be a debit" }
        require(credit.direction == Direction.CREDIT) { "The credit entry must be a credit" }
        require(debit.account != credit.account) { "A movement needs two different accounts" }
        require(debit.amount == credit.amount) { "Debit and credit must have the same amount" }
    }
}
