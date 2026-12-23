package com.finitess.bankiness.banking.adapter.out

import com.finitess.bankiness.IntegrationTest
import com.finitess.bankiness.banking.application.port.out.AccountRepository
import com.finitess.bankiness.banking.domain.Account
import com.finitess.bankiness.banking.domain.AccountNumber
import com.finitess.bankiness.banking.domain.AccountState
import com.finitess.bankiness.banking.domain.Money
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@IntegrationTest
@Transactional
class JdbcAccountRepositoryIntegrationTest(
    @Autowired private val accounts: AccountRepository,
    @Autowired private val transactions: TransactionTemplate,
    @Autowired private val jdbc: JdbcClient,
) {
    private val alice = AccountNumber("AAAAAAAA")
    private val bob = AccountNumber("BBBBBBBB")

    @Test
    fun `insert reports an account number that is already taken instead of failing`() {
        assertTrue(accounts.insert(Account(alice, AccountState.OPEN, Money.ZERO)))
        assertFalse(accounts.insert(Account(alice, AccountState.OPEN, Money(5))))
        assertEquals(Money.ZERO, accounts.find(alice)?.balance)
        assertTrue(accounts.insert(Account(bob, AccountState.OPEN, Money.ZERO)))
    }

    @Test
    fun `account numbers are case sensitive`() {
        assertTrue(accounts.insert(Account(AccountNumber("abcdefgh"), AccountState.OPEN, Money.ZERO)))
        assertTrue(accounts.insert(Account(AccountNumber("ABCDEFGH"), AccountState.OPEN, Money.ZERO)))
    }

    @Test
    fun `find, lock and update an account`() {
        assertNull(accounts.find(alice))
        assertNull(accounts.findForUpdate(alice))
        accounts.insert(Account(alice, AccountState.OPEN, Money.ZERO))

        val locked = accounts.findForUpdate(alice)!!
        accounts.update(locked.copy(balance = Money(70), state = AccountState.CLOSED))

        assertEquals(Account(alice, AccountState.CLOSED, Money(70)), accounts.find(alice))
    }

    @Test
    fun `update of a missing account fails`() {
        assertFailsWith<IllegalStateException> { accounts.update(Account(alice, AccountState.OPEN, Money.ZERO)) }
    }

    @Test
    fun `the database refuses a negative balance`() {
        accounts.insert(Account(alice, AccountState.OPEN, Money.ZERO))
        assertFailsWith<DataIntegrityViolationException> {
            jdbc.sql("UPDATE account SET balance = -1 WHERE account_number = 'AAAAAAAA'").update()
        }
    }

    @Test
    fun `external cash has a row but is not found as an account`() {
        val rows = jdbc.sql("SELECT count(*) FROM account WHERE account_number = '00000000'")
            .query(Int::class.java).single()
        assertEquals(1, rows)
        assertNull(accounts.find(AccountNumber.EXTERNAL_CASH))
        assertNull(accounts.findForUpdate(AccountNumber.EXTERNAL_CASH))
    }

    @Test
    fun `the database refuses a balance for external cash`() {
        assertFailsWith<DataIntegrityViolationException> {
            jdbc.sql("UPDATE account SET balance = 0 WHERE account_number = '00000000'").update()
        }
    }

    @Test
    fun `the database refuses a customer account without a balance`() {
        assertFailsWith<DataIntegrityViolationException> {
            jdbc.sql("INSERT INTO account (account_number, state) VALUES ('AAAAAAAA', 'OPEN')").update()
        }
    }

    @Test
    fun `update changes only the given account`() {
        accounts.insert(Account(alice, AccountState.OPEN, Money(10)))
        accounts.insert(Account(bob, AccountState.OPEN, Money(20)))

        accounts.update(Account(alice, AccountState.OPEN, Money(15)))

        assertEquals(Money(15), accounts.find(alice)?.balance)
        assertEquals(Money(20), accounts.find(bob)?.balance)
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED) // needs real commits on two connections
    fun `a locked account makes a second transaction wait and then see the new balance`() {
        accounts.insert(Account(alice, AccountState.OPEN, Money(100)))
        val locked = CountDownLatch(1)
        val finishFirst = CountDownLatch(1)
        try {
            val first = CompletableFuture.runAsync {
                transactions.executeWithoutResult {
                    val account = accounts.findForUpdate(alice)!!
                    locked.countDown()
                    finishFirst.await(10, TimeUnit.SECONDS)
                    accounts.update(account.copy(balance = Money(70)))
                }
            }
            assertTrue(locked.await(10, TimeUnit.SECONDS))

            val second = CompletableFuture.supplyAsync { transactions.execute { accounts.findForUpdate(alice) } }
            Thread.sleep(500)
            assertFalse(second.isDone, "the second transaction must wait for the row lock")
            assertEquals(Money(100), accounts.find(alice)?.balance, "a plain read does not wait")

            finishFirst.countDown()
            first.get(10, TimeUnit.SECONDS)
            assertEquals(Money(70), second.get(10, TimeUnit.SECONDS)?.balance)
        } finally {
            finishFirst.countDown()
            jdbc.sql("DELETE FROM account WHERE account_number = :number").param("number", alice.value).update()
        }
    }
}
