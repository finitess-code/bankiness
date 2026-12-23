package com.finitess.bankiness.idempotency

import com.finitess.bankiness.IntegrationTest
import com.finitess.bankiness.shared.uuidV7
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.databind.json.JsonMapper
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

@IntegrationTest
@Transactional
class JdbcIdempotencyStoreIntegrationTest(
    @Autowired private val store: IdempotencyStore,
    @Autowired private val json: JsonMapper,
    @Autowired private val transactions: TransactionTemplate,
    @Autowired private val jdbc: JdbcClient,
) {
    private val key = uuidV7()
    private val request = IdempotentRequest("POST", "/transfers", """{"from":"AAAAAAAA","to":"BBBBBBBB","amount":5}""")
    private val response = StoredResponse(200, """{"transactionId":"x"}""")

    @AfterEach
    fun cleanUp() {
        jdbc.sql("DELETE FROM idempotency WHERE idempotency_key = :key").param("key", key).update()
    }

    @Test
    fun `the first request is saved and a retry gets the stored response`() {
        assertEquals(SaveResult.NewRequest, store.saveIfNew(key, request))
        store.saveResponse(key, response)

        val retry = store.saveIfNew(key, request) as SaveResult.SameRequest

        assertEquals(200, retry.response.status)
        assertEquals(json.readTree(response.body), json.readTree(retry.response.body))
    }

    @Test
    fun `the same request in another key order or spacing is still the same request`() {
        store.saveIfNew(key, request)
        store.saveResponse(key, response)

        val reordered = request.copy(body = """{ "amount": 5, "to": "BBBBBBBB", "from": "AAAAAAAA" }""")

        assertEquals(SaveResult.SameRequest::class, store.saveIfNew(key, reordered)::class)
    }

    @Test
    fun `a different body, path or method is a conflict`() {
        store.saveIfNew(key, request)
        store.saveResponse(key, response)

        val otherBody = """{"from":"AAAAAAAA","to":"BBBBBBBB","amount":6}"""
        assertEquals(SaveResult.DifferentRequest, store.saveIfNew(key, request.copy(body = otherBody)))
        assertEquals(SaveResult.DifferentRequest, store.saveIfNew(key, request.copy(path = "/other")))
        assertEquals(SaveResult.DifferentRequest, store.saveIfNew(key, request.copy(method = "PUT")))
    }

    @Test
    fun `the key is unique across endpoints`() {
        store.saveIfNew(key, request)
        store.saveResponse(key, response)

        assertEquals(SaveResult.DifferentRequest, store.saveIfNew(key, IdempotentRequest("POST", "/accounts", "")))
    }

    @Test
    fun `a request without a body is saved and recognised on a retry`() {
        val close = IdempotentRequest("POST", "/accounts/AAAAAAAA/close", "")
        assertEquals(SaveResult.NewRequest, store.saveIfNew(key, close))
        store.saveResponse(key, response)

        assertEquals(SaveResult.SameRequest::class, store.saveIfNew(key, close)::class)
    }

    @Test
    fun `saving a response for an unknown key fails`() {
        assertFailsWith<IllegalStateException> { store.saveResponse(key, response) }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED) // needs real commits on two connections
    fun `a concurrent duplicate waits for the first request and then gets its response`() {
        val firstHasKey = CountDownLatch(1)
        val finishFirst = CountDownLatch(1)
        val first = CompletableFuture.supplyAsync {
            transactions.execute {
                store.saveIfNew(key, request)
                firstHasKey.countDown()
                finishFirst.await()
                store.saveResponse(key, response)
            }
        }
        firstHasKey.await()

        val second = CompletableFuture.supplyAsync { transactions.execute { store.saveIfNew(key, request) } }
        Thread.sleep(500)
        assertFalse(second.isDone, "the duplicate must wait while the first request is still running")

        finishFirst.countDown()
        first.get(10, TimeUnit.SECONDS)
        val replay = second.get(10, TimeUnit.SECONDS) as SaveResult.SameRequest
        assertEquals(200, replay.response.status)
        assertEquals(json.readTree(response.body), json.readTree(replay.response.body))
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED) // needs real commits on two connections
    fun `when the first request rolls back, the waiting duplicate is saved as a new request`() {
        val firstHasKey = CountDownLatch(1)
        val finishFirst = CountDownLatch(1)
        val first = CompletableFuture.runAsync {
            transactions.execute { status ->
                store.saveIfNew(key, request)
                firstHasKey.countDown()
                finishFirst.await()
                status.setRollbackOnly()
            }
        }
        firstHasKey.await()

        val second = CompletableFuture.supplyAsync { transactions.execute { store.saveIfNew(key, request) } }
        Thread.sleep(500)
        assertFalse(second.isDone)

        finishFirst.countDown()
        first.get(10, TimeUnit.SECONDS)
        assertEquals(SaveResult.NewRequest, second.get(10, TimeUnit.SECONDS))
    }
}
