package com.drdisagree.teledrive.core.cloud

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.stringPreferencesKey
import com.drdisagree.teledrive.core.cloud.FakeCloudServer.Reply
import com.drdisagree.teledrive.core.crypto.CredentialCipher
import com.drdisagree.teledrive.domain.model.CloudProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Base64
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CloudAuthenticatorTest {

    private val provider = CloudProvider.GOOGLE_DRIVE
    private val file = File.createTempFile("cloud", ".preferences_pb").apply { delete() }
    private val dataStore = PreferenceDataStoreFactory.createWithPath { file.toOkioPath() }
    private val store = CloudCredentialStore(dataStore, ReversingCipher)

    @Test
    fun `signing in proves the code request and stores a sealed account`() = runBlocking {
        FakeCloudServer { _, _ ->
            Reply(200, """{"access_token":"at-1","refresh_token":"rt-1","expires_in":3600}""")
        }.use { server ->
            val auth = authenticator(server)
            var asked = emptyMap<String, String>()
            auth.signIn(provider, "id-1", "secret-1") { url ->
                asked = parameters(url)
                browser("${asked["redirect_uri"]}/?state=someone-else&code=stolen")
                browser("${asked["redirect_uri"]}/?state=${asked["state"]}&code=good")
            }

            val exchange = parameters("?" + server.calls.single().body.decodeToString())
            assertEquals("good", exchange["code"])
            assertEquals(asked["redirect_uri"], exchange["redirect_uri"])
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(exchange.getValue("code_verifier").encodeToByteArray())
            assertEquals(asked["code_challenge"], Base64.getUrlEncoder().withoutPadding().encodeToString(digest))

            assertEquals("rt-1", store.get(provider)!!.refreshToken)
            assertEquals("at-1", auth.accessToken(provider))
            assertEquals(1, server.calls.size)
            val raw = dataStore.data.first()[stringPreferencesKey("cloud_account_google_drive")]!!
            assertFalse(raw.contains("rt-1"))
            assertFalse(Base64.getDecoder().decode(raw).decodeToString().contains("rt-1"))
        }
    }

    @Test
    fun `refusing access in the browser ends the sign in`() = runBlocking {
        FakeCloudServer { _, _ -> Reply(500) }.use { server ->
            try {
                authenticator(server).signIn(provider, "id", null) { url ->
                    val asked = parameters(url)
                    browser("${asked["redirect_uri"]}/?state=${asked["state"]}&error=access_denied")
                }
                fail()
            } catch (e: CloudException) {
                assertEquals(CloudException.Reason.SIGN_IN, e.reason)
            }
            assertNull(store.get(provider))
        }
    }

    @Test
    fun `cancelling releases the waiting address`() = runBlocking {
        FakeCloudServer { _, _ -> Reply(500) }.use { server ->
            val opened = CompletableDeferred<String>()
            val job = launch { authenticator(server).signIn(provider, "id", null) { opened.complete(it) } }
            val redirect = parameters(opened.await()).getValue("redirect_uri")
            withTimeout(5.seconds) { job.cancelAndJoin() }
            assertTrue(runCatching { URI(redirect).toURL().readText() }.isFailure)
        }
    }

    @Test
    fun `a rotated refresh token replaces the old one`() = runBlocking {
        store.save(provider, CloudCredentials("id", "secret", "old"))
        FakeCloudServer { _, _ -> Reply(200, """{"access_token":"a","refresh_token":"new","expires_in":3600}""") }
            .use { server ->
                assertEquals("a", authenticator(server).accessToken(provider))
                assertEquals("new", store.get(provider)!!.refreshToken)
            }
    }

    @Test
    fun `a revoked sign in is remembered as expired`() = runBlocking {
        store.save(provider, CloudCredentials("id", "secret", "old", "me@example.com"))
        FakeCloudServer { _, _ -> Reply(400, """{"error":"invalid_grant","error_description":"revoked"}""") }
            .use { server ->
                val error = runCatching { authenticator(server).accessToken(provider) }.exceptionOrNull()
                assertEquals(CloudException.Reason.SIGN_IN, (error as CloudException).reason)
                assertTrue(store.get(provider)!!.expired)
            }
    }

    private fun authenticator(server: FakeCloudServer) =
        CloudAuthenticator(store) { CloudEndpoints.Google.copy(token = "${server.base}/token") }

    private fun parameters(url: String) = url.substringAfter('?').split('&').associate {
        it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8")
    }

    private fun browser(url: String) {
        thread {
            (URI(url).toURL().openConnection() as HttpURLConnection).apply { responseCode }.disconnect()
        }.join(200)
    }

    private object ReversingCipher : CredentialCipher {
        override fun encrypt(plaintext: ByteArray) = plaintext.reversedArray()
        override fun decrypt(ciphertext: ByteArray) = ciphertext.reversedArray()
    }
}
