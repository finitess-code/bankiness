package com.finitess.bankiness.banking.domain

import org.jmolecules.ddd.annotation.Entity
import java.util.UUID

enum class Direction { DEBIT, CREDIT }

@Entity
data class LedgerEntry(
    val id: UUID,
    val account: AccountNumber,
    val direction: Direction,
    val amount: Money,
    val balanceAfter: Money?,
) {
    init {
        require(amount.minor in 1..MAX_AMOUNT) { "An entry moves between 1 and $MAX_AMOUNT minor units" }
        require((balanceAfter == null) == account.isExternalCash) {
            "Only external cash has no balance after an entry"
        }
    }

    companion object {
        const val MAX_AMOUNT = 100_000_000L
    }
}
