package com.finitess.bankiness.banking.application.port.out

import com.finitess.bankiness.banking.domain.Account
import com.finitess.bankiness.banking.domain.AccountNumber
import org.jmolecules.architecture.hexagonal.SecondaryPort

@SecondaryPort
interface AccountRepository {

    fun insert(account: Account): Boolean

    fun find(number: AccountNumber): Account?

    // callers lock several accounts one at a time, in ascending account number order
    fun findForUpdate(number: AccountNumber): Account?

    fun update(account: Account)
}
