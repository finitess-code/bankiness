package com.finitess.bankiness.banking.application.port.out

import com.finitess.bankiness.banking.domain.AccountNumber
import com.finitess.bankiness.banking.domain.LedgerTransaction
import org.jmolecules.architecture.hexagonal.SecondaryPort
import java.util.UUID

@SecondaryPort
interface LedgerRepository {

    fun append(transaction: LedgerTransaction)

    fun history(account: AccountNumber, limit: Int, before: UUID?): List<HistoryEntry>
}
