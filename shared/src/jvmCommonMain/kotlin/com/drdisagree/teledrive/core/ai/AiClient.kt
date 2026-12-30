package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.domain.model.AiProvider

/** Every call fails with an [AiException]. */
interface AiClient {

    /** Models this key may use that can hold a conversation, best guess first. */
    suspend fun models(): List<String>

    suspend fun complete(system: String, turns: List<AiTurn>, tools: List<AiToolSpec>): AiTurn.Assistant
}

fun interface AiClients {

    fun of(account: AiAccount): AiClient
}

internal fun clientFor(account: AiAccount): AiClient = when (account.provider) {
    AiProvider.CLAUDE -> ClaudeClient(account)
    else -> OpenAiClient(account)
}
