package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.core.ai.AiException.Reason
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal object AiHttp {

    private class Body(val type: String, val bytes: ByteArray)

    suspend fun get(url: String, headers: Map<String, String>): JsonObject = send("GET", url, headers, null)

    suspend fun post(url: String, headers: Map<String, String>, body: JsonObject): JsonObject =
        send("POST", url, headers, Body("application/json", body.toString().encodeToByteArray()))

    /** A form with one file, the way recordings are sent. */
    suspend fun postFile(
        url: String,
        headers: Map<String, String>,
        fields: Map<String, String>,
        fileName: String,
        fileType: String,
        file: ByteArray
    ): JsonObject {
        val boundary = "raydrive-" + UUID.randomUUID()
        val out = ByteArrayOutputStream(file.size + 1024)
        fun line(text: String) = out.write("$text\r\n".encodeToByteArray())
        fields.forEach { (name, value) ->
            line("--$boundary")
            line("Content-Disposition: form-data; name=\"$name\"")
            line("")
            line(value)
        }
        line("--$boundary")
        line("Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"")
        line("Content-Type: $fileType")
        line("")
        out.write(file)
        line("")
        line("--$boundary--")
        return send("POST", url, headers, Body("multipart/form-data; boundary=$boundary", out.toByteArray()))
    }

    /** Stopping the conversation closes the connection, so no more is generated or paid for. */
    private suspend fun send(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: Body?
    ): JsonObject = coroutineScope {
        requireSafe(url)
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        val watch = launch(Dispatchers.IO, CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                connection.disconnect()
            }
        }
        try {
            withContext(Dispatchers.IO) { exchange(connection, method, headers, body) }
        } finally {
            watch.cancel()
        }
    }

    private suspend fun exchange(
        connection: HttpURLConnection,
        method: String,
        headers: Map<String, String>,
        body: Body?
    ): JsonObject {
        val (code, text) = try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            headers.forEach(connection::setRequestProperty)
            if (body != null) {
                connection.setRequestProperty("Content-Type", body.type)
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(body.bytes.size)
                connection.outputStream.use { it.write(body.bytes) }
            }
            val code = connection.responseCode
            val stream = if (code >= 400) connection.errorStream else connection.inputStream
            code to stream?.use { it.readBytes().decodeToString() }.orEmpty()
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            throw AiException(Reason.NETWORK, e.message, e)
        }
        val json = try {
            Json.parseToJsonElement(text)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (code !in 200..299) throw failure(code, json, text)
        return json as? JsonObject ?: throw AiException(Reason.OTHER, "Unreadable answer")
    }

    /** A key sent over plain HTTP can be read on the way, so that is only for one's own network. */
    fun requireSafe(url: String) {
        val uri = runCatching { URI(url) }.getOrNull()
        val host = uri?.host?.lowercase()?.trim('[', ']') ?: throw AiException(Reason.UNSAFE_ADDRESS)
        if (uri.scheme.equals("https", ignoreCase = true)) return
        if (!uri.scheme.equals("http", ignoreCase = true) || !isLocal(host)) {
            throw AiException(Reason.UNSAFE_ADDRESS)
        }
    }

    private fun isLocal(host: String): Boolean =
        host == "localhost" || host == "::1" || host.endsWith(".local") || LOCAL_IPV4.matches(host)

    internal fun failure(code: Int, json: JsonElement?, text: String): AiException {
        // Gemini wraps the same object in a list.
        val answer = json as? JsonObject ?: (json as? JsonArray)?.firstOrNull() as? JsonObject
        val error = answer?.get("error")
        val message = when (error) {
            is JsonObject -> (error["message"] as? JsonPrimitive)?.contentOrNull
            is JsonPrimitive -> error.contentOrNull
            else -> null
        }
        val lower = text.lowercase()
        val reason = when {
            "insufficient_quota" in lower || "credit balance is too low" in lower || code == 402 -> Reason.NO_CREDIT
            code == 401 || "api key not valid" in lower || "api_key_invalid" in lower -> Reason.KEY_REFUSED
            code == 403 -> Reason.KEY_REFUSED
            code == 404 -> Reason.MODEL_MISSING
            code == 413 || "context_length" in lower || "prompt is too long" in lower -> Reason.TOO_LONG
            code == 429 -> Reason.RATE_LIMITED
            code >= 500 -> Reason.NETWORK
            else -> Reason.OTHER
        }
        return AiException(reason, message?.take(MAX_MESSAGE) ?: "HTTP $code")
    }

    private val LOCAL_IPV4 = Regex(
        "127(?:\\.\\d{1,3}){3}|10(?:\\.\\d{1,3}){3}|192\\.168(?:\\.\\d{1,3}){2}|172\\.(?:1[6-9]|2\\d|3[01])(?:\\.\\d{1,3}){2}"
    )
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 180_000
    private const val MAX_MESSAGE = 300
}
