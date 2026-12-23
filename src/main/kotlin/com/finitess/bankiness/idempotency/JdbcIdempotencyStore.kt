package com.finitess.bankiness.idempotency

import org.jmolecules.architecture.hexagonal.SecondaryAdapter
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.util.UUID

@SecondaryAdapter
@Repository
class JdbcIdempotencyStore(private val jdbc: JdbcClient) : IdempotencyStore {

    override fun saveIfNew(key: UUID, request: IdempotentRequest): SaveResult =
        if (insertIfAbsent(key, request)) SaveResult.NewRequest else compareWithStored(key, request)

    override fun saveResponse(key: UUID, response: StoredResponse) {
        val updated = jdbc.sql(
            """
            UPDATE idempotency SET response_status = :status, response_body = CAST(:body AS jsonb)
            WHERE idempotency_key = :key
            """,
        )
            .param("key", key)
            .param("status", response.status)
            .param("body", response.body)
            .update()
        check(updated == 1) { "Idempotency key $key was not saved" }
    }

    private fun insertIfAbsent(key: UUID, request: IdempotentRequest): Boolean =
        jdbc.sql(
            """
            INSERT INTO idempotency (idempotency_key, method, path, request_body)
            VALUES (:key, :method, :path, CAST(:body AS jsonb))
            ON CONFLICT (idempotency_key) DO NOTHING
            """,
        )
            .param("key", key)
            .param("method", request.method)
            .param("path", request.path)
            .param("body", request.jsonBody())
            .update() == 1

    // the stored row is committed: the insert waited for any concurrent transaction with the same key
    private fun compareWithStored(key: UUID, request: IdempotentRequest): SaveResult =
        jdbc.sql(
            """
            SELECT method = :method AND path = :path AND request_body = CAST(:body AS jsonb) AS same_request,
                   response_status, CAST(response_body AS text) AS response_body
            FROM idempotency
            WHERE idempotency_key = :key
            """,
        )
            .param("key", key)
            .param("method", request.method)
            .param("path", request.path)
            .param("body", request.jsonBody())
            .query { rs, _ ->
                if (rs.getBoolean("same_request")) {
                    SaveResult.SameRequest(
                        StoredResponse(rs.getInt("response_status"), rs.getString("response_body")),
                    )
                } else {
                    SaveResult.DifferentRequest
                }
            }
            .single()

    private fun IdempotentRequest.jsonBody() = body.ifBlank { "{}" }
}
