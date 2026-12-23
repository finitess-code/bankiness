package com.finitess.bankiness.banking.application.port.out

import com.finitess.bankiness.banking.domain.AccountNumber
import com.finitess.bankiness.banking.domain.Direction
import com.finitess.bankiness.banking.domain.Money
import com.finitess.bankiness.banking.domain.TransactionType
import java.time.Instant
import java.util.UUID

data class HistoryEntry(
    val id: UUID,
    val transactionId: UUID,
    val type: TransactionType,
    val direction: Direction,
    val counterparty: AccountNumber,
    val amount: Money,
    val balanceAfter: Money,
    val createdAt: Instant,
)
