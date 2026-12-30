package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.core.ai.AiException.Reason
import kotlin.io.encoding.Base64
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

internal class ClaudeClient(private val account: AiAccount) : AiClient {

    private val headers = mapOf("x-api-key" to account.apiKey, "anthropic-version" to VERSION)

    override suspend fun models(): List<String> =
        AiHttp.get("${account.baseUrl}/models?limit=100", headers).ids("data")
            .sortedByDescending { "sonnet" in it }

    override suspend fun complete(
        system: String,
        turns: List<AiTurn>,
        tools: List<AiToolSpec>
    ): AiTurn.Assistant {
        val answer = AiHttp.post("${account.baseUrl}/messages", headers, request(system, turns, tools))
        val content = answer["content"] as? JsonArray ?: JsonArray(emptyList())
        val blocks = content.filterIsInstance<JsonObject>()
        when (answer.string("stop_reason")) {
            "refusal" -> throw AiException(Reason.REFUSED)
            "max_tokens", "model_context_window_exceeded" -> throw AiException(Reason.TOO_LONG)
        }
        return AiTurn.Assistant(
            reply = AiReply(
                text = blocks.filter { it.string("type") == "text" }
                    .mapNotNull { it.string("text") }.joinToString("").trim(),
                calls = blocks.filter { it.string("type") == "tool_use" }.map {
                    AiToolCall(
                        id = it.string("id").orEmpty(),
                        name = it.string("name").orEmpty(),
                        arguments = it["input"] as? JsonObject ?: JsonObject(emptyMap())
                    )
                }
            ),
            raw = buildJsonObject {
                put("role", "assistant")
                put("content", content)
            }
        )
    }

    internal fun request(system: String, turns: List<AiTurn>, tools: List<AiToolSpec>) = buildJsonObject {
        put("model", account.model)
        put("max_tokens", MAX_TOKENS)
        put("system", system)
        // Every step resends the conversation; caching makes the repeated part far cheaper.
        putJsonObject("cache_control") { put("type", "ephemeral") }
        putJsonArray("tools") {
            tools.forEach { tool ->
                addJsonObject {
                    put("name", tool.name)
                    put("description", tool.description)
                    put("input_schema", tool.schema)
                }
            }
        }
        put("messages", buildJsonArray { turns.forEach { add(message(it)) } })
    }

    private fun message(turn: AiTurn): JsonObject = when (turn) {
        is AiTurn.Assistant -> turn.raw
        is AiTurn.User -> buildJsonObject {
            put("role", "user")
            putJsonArray("content") {
                turn.images.forEach { add(picture(it)) }
                addJsonObject {
                    put("type", "text")
                    put("text", turn.text)
                }
            }
        }

        is AiTurn.Results -> buildJsonObject {
            put("role", "user")
            putJsonArray("content") {
                turn.results.forEach { result ->
                    addJsonObject {
                        put("type", "tool_result")
                        put("tool_use_id", result.callId)
                        if (result.failed) put("is_error", true)
                        putJsonArray("content") {
                            addJsonObject {
                                put("type", "text")
                                put("text", result.text)
                            }
                            result.images.forEach { add(picture(it)) }
                        }
                    }
                }
            }
        }
    }

    private fun picture(jpeg: ByteArray): JsonObject = buildJsonObject {
        put("type", "image")
        putJsonObject("source") {
            put("type", "base64")
            put("media_type", "image/jpeg")
            put("data", Base64.encode(jpeg))
        }
    }

    private companion object {
        const val VERSION = "2023-06-01"
        const val MAX_TOKENS = 8192
    }
}

internal fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.ids(key: String): List<String> =
    (this[key] as? JsonArray)?.filterIsInstance<JsonObject>()?.mapNotNull { it.string("id") }.orEmpty()
