package com.drdisagree.teledrive.core.cloud

import com.drdisagree.teledrive.core.cloud.CloudException.Reason
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

internal class CloudResponse(
    val code: Int,
    val body: String,
    private val header: (String) -> String?
) {
    fun header(name: String): String? = header.invoke(name)

    fun json(): JsonObject = runCatching { Json.parseToJsonElement(body) as JsonObject }
        .getOrElse { throw CloudException(Reason.OTHER, "Unreadable answer", it) }
}

/** Redirects are never followed automatically: a download link must not receive the access token. */
internal object CloudHttp {

    fun request(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null,
        accept: (Int) -> Boolean = { it in 200..299 }
    ): CloudResponse = network {
        val connection = open(method, url, headers)
        try {
            if (body != null) {
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            val stream = if (code >= 400) connection.errorStream else connection.inputStream
            val response = CloudResponse(
                code = code,
                body = stream?.use { it.readBytes().decodeToString() }.orEmpty(),
                header = connection::getHeaderField
            )
            if (!accept(code)) throw failure(response)
            response
        } finally {
            connection.disconnect()
        }
    }

    /** The caller closes the stream, which also ends the connection. */
    fun stream(url: String, headers: Map<String, String>, offset: Long = 0): InputStream = network {
        val range = if (offset > 0) mapOf("Range" to "bytes=$offset-") else emptyMap()
        var target = url
        var sent = headers + range
        repeat(MAX_REDIRECTS) {
            val connection = open("GET", target, sent)
            val code = connection.responseCode
            if (code in 200..299) {
                /* Taking a full answer for a partial one would corrupt the copy. */
                if (offset > 0 && code != HttpURLConnection.HTTP_PARTIAL) {
                    connection.disconnect()
                    throw CloudException(Reason.OTHER, "The server cannot continue a download")
                }
                return@network connection.inputStream
            }
            if (code in 300..399) {
                target = connection.getHeaderField("Location")
                    ?: throw CloudException(Reason.OTHER, "Redirect without a target")
                sent = range
                connection.disconnect()
            } else {
                val text = connection.errorStream?.use { it.readBytes().decodeToString() }.orEmpty()
                connection.disconnect()
                throw failure(CloudResponse(code, text) { null })
            }
        }
        throw CloudException(Reason.OTHER, "Too many redirects")
    }

    fun form(vararg fields: Pair<String, String?>): ByteArray = query(*fields).encodeToByteArray()

    fun query(vararg fields: Pair<String, String?>): String = fields
        .mapNotNull { (key, value) -> value?.let { "${encode(key)}=${encode(it)}" } }
        .joinToString("&")

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun open(method: String, url: String, headers: Map<String, String>): HttpURLConnection {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.instanceFollowRedirects = false
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.useCaches = false
        headers.forEach(connection::setRequestProperty)
        return connection
    }

    private inline fun <T> network(block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        throw CloudException(Reason.NETWORK, e.message, e)
    }

    internal fun failure(response: CloudResponse): CloudException {
        val error = runCatching { response.json()["error"] }.getOrNull()
        val message = when (error) {
            is JsonObject -> error.text("message")
            is JsonPrimitive -> response.json().text("error_description") ?: error.contentOrNull
            else -> null
        }
        val body = response.body
        val reason = when (response.code) {
            401 -> Reason.SIGN_IN
            400 -> if ("invalid_grant" in body) Reason.SIGN_IN else Reason.OTHER
            403 -> when {
                "storageQuotaExceeded" in body -> Reason.STORAGE_FULL
                "ateLimitExceeded" in body -> Reason.RATE_LIMITED
                "accessNotConfigured" in body || "SERVICE_DISABLED" in body -> Reason.API_DISABLED
                else -> Reason.OTHER
            }

            404, 410 -> Reason.NOT_FOUND
            429 -> Reason.RATE_LIMITED
            507 -> Reason.STORAGE_FULL
            in 500..599 -> Reason.NETWORK
            else -> Reason.OTHER
        }
        return CloudException(reason, message ?: "HTTP ${response.code}")
    }

    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 90_000
    private const val MAX_REDIRECTS = 6
}

internal fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

/** Google sends sizes as strings, Microsoft as numbers. */
internal fun JsonObject.long(key: String): Long? =
    (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }

internal fun JsonObject.child(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.list(key: String): List<JsonObject> =
    (this[key] as? List<*>)?.filterIsInstance<JsonElement>()?.filterIsInstance<JsonObject>().orEmpty()
