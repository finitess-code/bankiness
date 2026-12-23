package com.finitess.bankiness.idempotency

sealed interface SaveResult {
    data object NewRequest : SaveResult

    data class SameRequest(val response: StoredResponse) : SaveResult

    data object DifferentRequest : SaveResult
}
