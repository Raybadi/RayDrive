package com.drdisagree.teledrive.core.cloud

import com.drdisagree.teledrive.core.cloud.CloudException.Reason
import com.drdisagree.teledrive.domain.model.CloudProvider
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Sign-in happens in the browser and comes back to a one-time address on this device, so the app
 * never sees the account password.
 */
class CloudAuthenticator(
    private val store: CloudCredentialStore,
    private val endpoints: CloudEndpointSource
) {

    private class Access(val token: String, val expiresAt: Long)

    private val access = ConcurrentHashMap<CloudProvider, Access>()
    private val refreshing = Mutex()

    suspend fun signIn(
        provider: CloudProvider,
        clientId: String,
        clientSecret: String?,
        openUrl: (String) -> Unit
    ) {
        val endpoint = endpoints.of(provider)
        val verifier = randomToken()
        val state = randomToken()
        val server = withContext(Dispatchers.IO) {
            ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        }
        val redirect = "http://${endpoint.redirectHost}:${server.localPort}"
        val code = server.use {
            openUrl(authorizeUrl(endpoint, clientId, redirect, state, verifier))
            awaitCode(it, state)
        }
        val answer = withContext(Dispatchers.IO) {
            CloudHttp.request(
                method = "POST",
                url = endpoint.token,
                headers = FORM,
                body = CloudHttp.form(
                    "client_id" to clientId,
                    "client_secret" to clientSecret,
                    "code" to code,
                    "code_verifier" to verifier,
                    "grant_type" to "authorization_code",
                    "redirect_uri" to redirect
                )
            ).json()
        }
        val refreshToken = answer.text("refresh_token")
            ?: throw CloudException(Reason.SIGN_IN, "No refresh token was issued")
        remember(provider, answer.text("access_token"), answer.long("expires_in"))
        store.save(provider, CloudCredentials(clientId, clientSecret, refreshToken))
    }

    suspend fun accessToken(provider: CloudProvider): String {
        valid(provider)?.let { return it }
        return refreshing.withLock { valid(provider) ?: refresh(provider) }
    }

    fun forget(provider: CloudProvider) {
        access.remove(provider)
    }

    private fun valid(provider: CloudProvider): String? =
        access[provider]?.takeIf { it.expiresAt > System.currentTimeMillis() }?.token

    private suspend fun refresh(provider: CloudProvider): String {
        val credentials = store.get(provider)
            ?: throw CloudException(Reason.SIGN_IN, "Not signed in")
        val answer = try {
            withContext(Dispatchers.IO) {
                CloudHttp.request(
                    method = "POST",
                    url = endpoints.of(provider).token,
                    headers = FORM,
                    body = CloudHttp.form(
                        "client_id" to credentials.clientId,
                        "client_secret" to credentials.clientSecret,
                        "refresh_token" to credentials.refreshToken,
                        "grant_type" to "refresh_token"
                    )
                ).json()
            }
        } catch (e: CloudException) {
            if (e.reason == Reason.SIGN_IN) store.update(provider) { it.copy(expired = true) }
            throw e
        }
        val token = answer.text("access_token")
            ?: throw CloudException(Reason.SIGN_IN, "No access token was issued")
        remember(provider, token, answer.long("expires_in"))
        val rotated = answer.text("refresh_token")
        if (credentials.expired || (rotated != null && rotated != credentials.refreshToken)) {
            store.update(provider) {
                it.copy(refreshToken = rotated ?: it.refreshToken, expired = false)
            }
        }
        return token
    }

    private fun remember(provider: CloudProvider, token: String?, lifetimeSeconds: Long?) {
        token ?: return
        val lifetime = ((lifetimeSeconds ?: DEFAULT_LIFETIME) - EXPIRY_MARGIN).coerceAtLeast(0)
        access[provider] = Access(token, System.currentTimeMillis() + lifetime * 1000)
    }

    private fun authorizeUrl(
        endpoint: CloudEndpoints,
        clientId: String,
        redirect: String,
        state: String,
        verifier: String
    ): String {
        val challenge = encoder.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.encodeToByteArray())
        )
        val query = CloudHttp.query(
            "client_id" to clientId,
            "redirect_uri" to redirect,
            "response_type" to "code",
            "scope" to endpoint.scope,
            "state" to state,
            "code_challenge" to challenge,
            "code_challenge_method" to "S256",
            *endpoint.extraParameters.toTypedArray()
        )
        return "${endpoint.authorize}?$query"
    }

    /** Closing the socket is the only way to end a blocked accept when the user cancels. */
    private suspend fun awaitCode(server: ServerSocket, state: String): String = coroutineScope {
        val result = CompletableDeferred<String>()
        val listener = async(Dispatchers.IO) {
            server.soTimeout = SIGN_IN_TIMEOUT_MS
            try {
                while (!result.isCompleted) {
                    server.accept().use { socket -> answer(socket, state, result) }
                }
            } catch (_: SocketTimeoutException) {
                result.completeExceptionally(CloudException(Reason.SIGN_IN, "Sign-in timed out"))
            } catch (e: SocketException) {
                result.completeExceptionally(CloudException(Reason.SIGN_IN, "Sign-in was cancelled", e))
            }
        }
        try {
            result.await()
        } finally {
            server.close()
            listener.cancel()
        }
    }

    private fun answer(socket: Socket, state: String, result: CompletableDeferred<String>) {
        runCatching {
            socket.soTimeout = REQUEST_TIMEOUT_MS
            val target = socket.getInputStream().bufferedReader().readLine()
                ?.split(' ')?.getOrNull(1).orEmpty()
            val query = target.substringAfter('?', "").split('&')
                .filter { '=' in it }
                .associate { part ->
                    part.substringBefore('=') to URLDecoder.decode(part.substringAfter('='), "UTF-8")
                }
            val ours = query["state"] == state
            val code = query["code"]
            val page = if (ours && code != null) SUCCESS_PAGE else FAILURE_PAGE
            val status = if (ours) "200 OK" else "404 Not Found"
            val body = page.encodeToByteArray()
            socket.getOutputStream().apply {
                write(
                    ("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\n" +
                            "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n").encodeToByteArray()
                )
                write(body)
                flush()
            }
            when {
                !ours -> Unit
                code != null -> result.complete(code)
                else -> result.completeExceptionally(
                    CloudException(Reason.SIGN_IN, query["error_description"] ?: query["error"])
                )
            }
        }
    }

    private fun randomToken(): String =
        encoder.encodeToString(ByteArray(48).also(SecureRandom()::nextBytes))

    private companion object {
        val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
        val FORM = mapOf("Content-Type" to "application/x-www-form-urlencoded")
        const val DEFAULT_LIFETIME = 3600L
        const val EXPIRY_MARGIN = 120L
        const val SIGN_IN_TIMEOUT_MS = 5 * 60 * 1000
        const val REQUEST_TIMEOUT_MS = 5_000

        fun page(title: String, text: String) = """<!DOCTYPE html><html><head>
            <meta charset="utf-8"><meta name="viewport" content="width=device-width">
            <title>RayDrive</title></head>
            <body style="font-family:sans-serif;text-align:center;padding:20vh 24px;color:#fff;
            background:linear-gradient(135deg,#0369a1,#1d4ed8);min-height:60vh;margin:0">
            <h1>$title</h1><p>$text</p></body></html>"""

        val SUCCESS_PAGE = page(
            "RayDrive",
            "Akun terhubung. Kembali ke aplikasi RayDrive.<br>Connected. You can return to RayDrive."
        )
        val FAILURE_PAGE = page(
            "RayDrive",
            "Login belum berhasil. Coba lagi dari aplikasi.<br>Sign-in did not finish. Try again from the app."
        )
    }
}
