package com.finitess.bankiness.shared

import java.util.UUID
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlin.uuid.toJavaUuid

@OptIn(ExperimentalUuidApi::class)
fun uuidV7(): UUID = Uuid.generateV7().toJavaUuid()
