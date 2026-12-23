package com.finitess.bankiness.idempotency

import org.jmolecules.architecture.hexagonal.SecondaryPort
import java.util.UUID

@SecondaryPort
interface IdempotencyStore {

    // a concurrent request with the same key waits here until the first one commits or rolls back
    fun saveIfNew(key: UUID, request: IdempotentRequest): SaveResult

    fun saveResponse(key: UUID, response: StoredResponse)
}
