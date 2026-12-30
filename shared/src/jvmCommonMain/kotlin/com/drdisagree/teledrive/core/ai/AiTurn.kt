package com.drdisagree.teledrive.core.ai

import kotlinx.serialization.json.JsonObject

/** One step of the conversation as the provider sees it. */
sealed interface AiTurn {

    /** [images] are JPEG pictures the user attached. */
    class User(val text: String, val images: List<ByteArray> = emptyList()) : AiTurn

    /**
     * [raw] is the answer exactly as it came. It is sent back unchanged because models sign the
     * thinking behind their tool calls and refuse to go on without it.
     */
    data class Assistant(val reply: AiReply, val raw: JsonObject) : AiTurn

    data class Results(val results: List<AiToolResult>) : AiTurn
}

data class AiReply(val text: String, val calls: List<AiToolCall>)

data class AiToolCall(val id: String, val name: String, val arguments: JsonObject)

class AiToolResult(
    val callId: String,
    val text: String,
    val failed: Boolean = false,
    /** JPEG previews. */
    val images: List<ByteArray> = emptyList()
)

class AiToolSpec(val name: String, val description: String, val schema: JsonObject)
