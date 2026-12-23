package com.finitess.bankiness.idempotency

data class IdempotentRequest(val method: String, val path: String, val body: String)
