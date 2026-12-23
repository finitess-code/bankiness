package com.finitess.bankiness.banking.adapter.out

import com.finitess.bankiness.banking.application.port.out.HistoryEntry
import com.finitess.bankiness.banking.application.port.out.LedgerRepository
import com.finitess.bankiness.banking.domain.AccountNumber
import com.finitess.bankiness.banking.domain.Direction
import com.finitess.bankiness.banking.domain.LedgerEntry
import com.finitess.bankiness.banking.domain.LedgerTransaction
import com.finitess.bankiness.banking.domain.Money
import com.finitess.bankiness.banking.domain.TransactionType
import org.jmolecules.architecture.hexagonal.SecondaryAdapter
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@SecondaryAdapter
@Repository
class JdbcLedgerRepository(private val jdbc: JdbcClient) : LedgerRepository {

    override fun append(transaction: LedgerTransaction) {
        insert(transaction, transaction.debit, transaction.credit)
        insert(transaction, transaction.credit, transaction.debit)
    }

    private fun insert(transaction: LedgerTransaction, entry: LedgerEntry, other: LedgerEntry) {
        jdbc.sql(
            """
            INSERT INTO ledger_entry (id, transaction_id, type, account_number, counterparty_account,
                                      direction, amount, balance_after, created_at)
            VALUES (:id, :transactionId, :type, :account, :counterparty, :direction, :amount, :balanceAfter, :createdAt)
            """,
        )
            .param("id", entry.id)
            .param("transactionId", transaction.id)
            .param("type", transaction.type.name)
            .param("account", entry.account.value)
            .param("counterparty", other.account.value)
            .param("direction", entry.direction.name)
            .param("amount", entry.amount.minor)
            .param("balanceAfter", entry.balanceAfter?.minor, java.sql.Types.BIGINT)
            .param("createdAt", transaction.createdAt.atOffset(ZoneOffset.UTC))
            .update()
    }

    override fun history(account: AccountNumber, limit: Int, before: UUID?): List<HistoryEntry> {
        // two statements, because "(:before IS NULL OR id < :before)" can defeat the index
        val sql = if (before == null) {
            "$SELECT WHERE account_number = :account ORDER BY id DESC LIMIT :limit"
        } else {
            "$SELECT WHERE account_number = :account AND id < :before ORDER BY id DESC LIMIT :limit"
        }
        var statement = jdbc.sql(sql).param("account", account.value).param("limit", limit)
        if (before != null) statement = statement.param("before", before)
        return statement.query(ROW).list()
    }

    private companion object {
        const val SELECT = """
            SELECT id, transaction_id, type, counterparty_account, direction, amount, balance_after, created_at
            FROM ledger_entry"""

        val ROW = RowMapper { rs, _ ->
            HistoryEntry(
                id = rs.getObject("id", UUID::class.java),
                transactionId = rs.getObject("transaction_id", UUID::class.java),
                type = TransactionType.valueOf(rs.getString("type")),
                direction = Direction.valueOf(rs.getString("direction")),
                counterparty = AccountNumber(rs.getString("counterparty_account")),
                amount = Money(rs.getLong("amount")),
                balanceAfter = Money(rs.getLong("balance_after")),
                createdAt = rs.getObject("created_at", OffsetDateTime::class.java).toInstant(),
            )
        }
    }
}
