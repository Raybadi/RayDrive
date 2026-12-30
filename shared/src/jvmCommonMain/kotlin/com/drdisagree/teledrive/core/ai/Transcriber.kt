package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.domain.model.AiProvider
import com.drdisagree.teledrive.domain.model.DriveFile
import kotlin.io.encoding.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Turns a recording into words with the user's own key. Not every provider listens, so any saved
 * account that can is used when the chosen one cannot.
 */
class Transcriber(private val accounts: AiAccountStore, private val fetcher: FileFetcher) {

    enum class Problem { NO_LISTENER, TOO_LARGE, WRONG_KIND, NOT_FETCHED }

    class TranscriberException(val problem: Problem) : Exception(problem.name)

    suspend fun account(): AiAccount? {
        val saved = accounts.observeAll().first()
        return listOfNotNull(saved.active).plus(saved.all).firstOrNull { it.provider != AiProvider.CLAUDE }
    }

    suspend fun transcribe(file: DriveFile): String {
        val account = account() ?: throw TranscriberException(Problem.NO_LISTENER)
        val type = TYPES[file.extension.lowercase()] ?: throw TranscriberException(Problem.WRONG_KIND)
        if (file.sizeBytes > limitOf(account.provider)) throw TranscriberException(Problem.TOO_LARGE)
        val bytes = fetcher.withFile(file) { withContext(Dispatchers.IO) { it.readBytes() } }
            ?: throw TranscriberException(Problem.NOT_FETCHED)
        val text = when (account.provider) {
            AiProvider.GEMINI -> gemini(account, type, bytes)
            AiProvider.OPENROUTER -> chat(account, file.extension.lowercase(), bytes)
            else -> speech(account, file.extension.lowercase(), type, bytes)
        }
        return text.trim()
    }

    private fun bearer(account: AiAccount) =
        if (account.apiKey.isBlank()) emptyMap() else mapOf("Authorization" to "Bearer ${account.apiKey}")

    private suspend fun speech(account: AiAccount, extension: String, type: String, bytes: ByteArray): String {
        val answer = AiHttp.postFile(
            url = "${account.baseUrl}/audio/transcriptions",
            headers = bearer(account),
            fields = mapOf(
                "model" to if (account.provider == AiProvider.OPENAI) OPENAI_MODEL else SERVER_MODEL,
                "response_format" to "json"
            ),
            // The name of the file is nobody else's business; only its ending matters.
            fileName = "recording.$extension",
            fileType = type,
            file = bytes
        )
        return answer.string("text") ?: throw AiException(AiException.Reason.OTHER, "Empty answer")
    }

    private suspend fun gemini(account: AiAccount, type: String, bytes: ByteArray): String {
        val answer = AiHttp.post(
            "${account.baseUrl.removeSuffix("/openai")}/models/${account.model.removePrefix("models/")}:generateContent",
            mapOf("x-goog-api-key" to account.apiKey),
            buildJsonObject {
                putJsonArray("contents") {
                    addJsonObject {
                        putJsonArray("parts") {
                            addJsonObject { put("text", REQUEST) }
                            addJsonObject {
                                putJsonObject("inline_data") {
                                    put("mime_type", type)
                                    put("data", Base64.encode(bytes))
                                }
                            }
                        }
                    }
                }
            }
        )
        val candidate = (answer["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject
        if (candidate?.string("finishReason") == "MAX_TOKENS") throw AiException(AiException.Reason.TOO_LONG)
        val parts = (candidate?.get("content") as? JsonObject)?.get("parts") as? JsonArray
        return parts?.filterIsInstance<JsonObject>()?.mapNotNull { it.string("text") }?.joinToString("")
            ?: throw AiException(AiException.Reason.OTHER, "Empty answer")
    }

    private suspend fun chat(account: AiAccount, extension: String, bytes: ByteArray): String {
        val answer = AiHttp.post("${account.baseUrl}/chat/completions", bearer(account), buildJsonObject {
            put("model", account.model)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("content") {
                        addJsonObject {
                            put("type", "text")
                            put("text", REQUEST)
                        }
                        addJsonObject {
                            put("type", "input_audio")
                            putJsonObject("input_audio") {
                                put("data", Base64.encode(bytes))
                                put("format", extension)
                            }
                        }
                    }
                }
            }
        })
        val choice = (answer["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
        if (choice?.string("finish_reason") == "length") throw AiException(AiException.Reason.TOO_LONG)
        return (choice?.get("message") as? JsonObject)?.string("content")
            ?: throw AiException(AiException.Reason.OTHER, "Empty answer")
    }

    companion object {
        private const val OPENAI_MODEL = "gpt-transcribe"

        /** The name most self-hosted servers answer to. */
        private const val SERVER_MODEL = "whisper-1"
        private const val REQUEST =
            "Write down word for word what is said in this recording, in the language that is spoken. " +
                    "Start a new line when the speaker changes. Answer with the words only."
        private const val MB = 1024L * 1024

        /** Gemini takes 20 MB with everything around it, and the encoding makes a recording a third larger. */
        internal fun limitOf(provider: AiProvider): Long = when (provider) {
            AiProvider.GEMINI, AiProvider.OPENROUTER -> 14 * MB
            else -> 25 * MB
        }

        private val TYPES = mapOf(
            "mp3" to "audio/mp3", "m4a" to "audio/m4a", "wav" to "audio/wav", "ogg" to "audio/ogg", "oga" to "audio/ogg",
            "opus" to "audio/ogg", "flac" to "audio/flac", "aac" to "audio/aac", "mpga" to "audio/mpeg",
            "webm" to "audio/webm", "mp4" to "audio/mp4"
        )

        fun canRead(file: DriveFile): Boolean = file.extension.lowercase() in TYPES
    }
}
