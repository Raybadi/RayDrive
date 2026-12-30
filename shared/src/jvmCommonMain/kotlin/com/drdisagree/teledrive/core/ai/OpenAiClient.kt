package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.core.ai.AiException.Reason
import com.drdisagree.teledrive.domain.model.AiProvider
import kotlin.io.encoding.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** The chat completions format, which Gemini, OpenRouter and most local servers speak too. */
internal class OpenAiClient(private val account: AiAccount) : AiClient {

    private val headers = buildMap {
        // A local server needs no key.
        if (account.apiKey.isNotBlank()) put("Authorization", "Bearer ${account.apiKey}")
    }

    override suspend fun models(): List<String> {
        val ids = AiHttp.get("${account.baseUrl}/models", headers).ids("data").map { it.removePrefix("models/") }
        val chat = ids.filterNot { id -> NOT_CHAT.any { it in id.lowercase() } }
        return if (account.provider == AiProvider.GEMINI) {
            chat.sortedWith(compareByDescending<String> { "flash" in it && "lite" !in it }.thenByDescending { it })
        } else {
            chat
        }
    }

    override suspend fun complete(
        system: String,
        turns: List<AiTurn>,
        tools: List<AiToolSpec>
    ): AiTurn.Assistant {
        val answer = AiHttp.post("${account.baseUrl}/chat/completions", headers, request(system, turns, tools))
        val choice = (answer["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
            ?: throw AiException(Reason.OTHER, "Empty answer")
        val message = choice["message"] as? JsonObject ?: throw AiException(Reason.OTHER, "Empty answer")
        val calls = (message["tool_calls"] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
        when (choice.string("finish_reason")) {
            "length" -> throw AiException(Reason.TOO_LONG)
            "content_filter" -> throw AiException(Reason.REFUSED)
        }
        message.string("refusal")?.takeIf { it.isNotBlank() && calls.isEmpty() }
            ?.let { throw AiException(Reason.REFUSED, it) }
        return AiTurn.Assistant(
            reply = AiReply(message.string("content").orEmpty().trim(), calls.map(::call)),
            raw = JsonObject(
                message.filterKeys { it in SENT_BACK } +
                        ("role" to kotlinx.serialization.json.JsonPrimitive("assistant")) +
                        ("content" to (message["content"] ?: JsonNull))
            )
        )
    }

    private fun call(call: JsonObject): AiToolCall {
        val function = call["function"] as? JsonObject
        val arguments = function?.string("arguments").orEmpty().ifBlank { "{}" }
        return AiToolCall(
            id = call.string("id").orEmpty(),
            name = function?.string("name").orEmpty(),
            // The model can write broken JSON; the tool then says which fields are missing.
            arguments = runCatching { Json.parseToJsonElement(arguments) as JsonObject }
                .getOrDefault(JsonObject(emptyMap()))
        )
    }

    internal fun request(system: String, turns: List<AiTurn>, tools: List<AiToolSpec>) = buildJsonObject {
        put("model", account.model)
        putJsonArray("messages") {
            addJsonObject {
                put("role", "system")
                put("content", system)
            }
            turns.forEach { addTurn(it) }
        }
        if (tools.isNotEmpty()) {
            putJsonArray("tools") {
                tools.forEach { tool ->
                    addJsonObject {
                        put("type", "function")
                        putJsonObject("function") {
                            put("name", tool.name)
                            put("description", tool.description)
                            put("parameters", tool.schema)
                        }
                    }
                }
            }
        }
    }

    private fun JsonArrayBuilder.addTurn(turn: AiTurn) {
        when (turn) {
            is AiTurn.Assistant -> add(turn.raw)
            is AiTurn.User -> if (turn.images.isEmpty()) {
                addJsonObject {
                    put("role", "user")
                    put("content", turn.text)
                }
            } else {
                addImages(turn.text, turn.images)
            }

            is AiTurn.Results -> {
                turn.results.forEach { result ->
                    addJsonObject {
                        put("role", "tool")
                        put("tool_call_id", result.callId)
                        put("content", result.text)
                    }
                }
                // Tool messages only carry text here, so pictures follow as a user message.
                val images = turn.results.flatMap { it.images }
                if (images.isNotEmpty()) addImages("The pictures the tool returned, in order:", images)
            }
        }
    }

    private fun JsonArrayBuilder.addImages(text: String, images: List<ByteArray>) = addJsonObject {
        put("role", "user")
        putJsonArray("content") {
            addJsonObject {
                put("type", "text")
                put("text", text)
            }
            images.forEach { image ->
                addJsonObject {
                    put("type", "image_url")
                    putJsonObject("image_url") { put("url", "data:image/jpeg;base64,${Base64.encode(image)}") }
                }
            }
        }
    }

    private companion object {
        /** Gemini signs its calls in extra_content; the reasoning fields belong to other servers. */
        val SENT_BACK = setOf("tool_calls", "extra_content", "reasoning_content", "reasoning_details")
        val NOT_CHAT = listOf(
            "embed", "image", "audio", "tts", "whisper", "transcri", "realtime", "live", "moderation",
            "dall-e", "sora", "veo", "imagen", "babbage", "davinci", "instruct", "aqa", "lyria", "robotics"
        )
    }
}
