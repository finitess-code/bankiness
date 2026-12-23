package com.finitess.bankiness.banking.adapter.out

import com.finitess.bankiness.banking.application.port.out.AccountRepository
import com.finitess.bankiness.banking.domain.Account
import com.finitess.bankiness.banking.domain.AccountNumber
import com.finitess.bankiness.banking.domain.AccountState
import com.finitess.bankiness.banking.domain.Money
import org.jmolecules.architecture.hexagonal.SecondaryAdapter
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@SecondaryAdapter
@Repository
class JdbcAccountRepository(private val jdbc: JdbcClient) : AccountRepository {

    // ON CONFLICT, not a caught duplicate key error: a failed INSERT aborts the transaction,
    // which also holds the idempotency key
    override fun insert(account: Account): Boolean =
        jdbc.sql(
            """
            INSERT INTO account (account_number, state, balance)
            VALUES (:number, :state, :balance)
            ON CONFLICT (account_number) DO NOTHING
            """,
        )
            .param("number", account.number.value)
            .param("state", account.state.name)
            .param("balance", account.balance.minor)
            .update() == 1

    override fun find(number: AccountNumber): Account? = select(number, lock = false)

    override fun findForUpdate(number: AccountNumber): Account? = select(number, lock = true)

    override fun update(account: Account) {
        val updated = jdbc.sql(
            "UPDATE account SET state = :state, balance = :balance, updated_at = now() WHERE account_number = :number",
        )
            .param("number", account.number.value)
            .param("state", account.state.name)
            .param("balance", account.balance.minor)
            .update()
        check(updated == 1) { "Account ${account.number} does not exist" }
    }

    private fun select(number: AccountNumber, lock: Boolean): Account? {
        if (number.isExternalCash) return null
        val query = "SELECT account_number, state, balance FROM account WHERE account_number = :number"
        return jdbc.sql(if (lock) "$query FOR UPDATE" else query)
            .param("number", number.value)
            .query { rs, _ ->
                Account(
                    AccountNumber(rs.getString("account_number")),
                    AccountState.valueOf(rs.getString("state")),
                    Money(rs.getLong("balance")),
                )
            }
            .optional()
            .orElse(null)
    }
}
