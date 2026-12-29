package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.domain.model.AiProvider
import kotlinx.serialization.Serializable

/** One account per provider; [using] is the one the assistant talks to. */
@Serializable
data class AiAccounts(val all: List<AiAccount>, val using: AiProvider? = null) {

    constructor() : this(emptyList())

    val active: AiAccount? get() = all.firstOrNull { it.provider == using } ?: all.firstOrNull()
}
