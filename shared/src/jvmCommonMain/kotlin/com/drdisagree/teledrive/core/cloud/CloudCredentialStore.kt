package com.drdisagree.teledrive.core.cloud

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.drdisagree.teledrive.core.crypto.CredentialCipher
import com.drdisagree.teledrive.domain.model.CloudProvider
import kotlin.io.encoding.Base64
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/** Everything is sealed with the same cipher that protects the Telegram credentials. */
class CloudCredentialStore(
    private val dataStore: DataStore<Preferences>,
    private val cipher: CredentialCipher
) {

    fun observe(provider: CloudProvider): Flow<CloudCredentials?> =
        dataStore.data.map { read(it, provider) }

    suspend fun get(provider: CloudProvider): CloudCredentials? =
        read(dataStore.data.first(), provider)

    suspend fun save(provider: CloudProvider, credentials: CloudCredentials) {
        val sealed = Base64.encode(
            cipher.encrypt(json.encodeToString(CloudCredentials.serializer(), credentials).encodeToByteArray())
        )
        dataStore.edit { it[key(provider)] = sealed }
    }

    /** Skipped once the account was removed, so a late token refresh cannot bring it back. */
    suspend fun update(provider: CloudProvider, transform: (CloudCredentials) -> CloudCredentials) {
        get(provider)?.let { save(provider, transform(it)) }
    }

    suspend fun remove(provider: CloudProvider) {
        dataStore.edit { it.remove(key(provider)) }
    }

    private fun read(data: Preferences, provider: CloudProvider): CloudCredentials? =
        data[key(provider)]?.let { sealed ->
            runCatching {
                json.decodeFromString(
                    CloudCredentials.serializer(),
                    cipher.decrypt(Base64.decode(sealed)).decodeToString()
                )
            }.getOrNull()
        }

    private fun key(provider: CloudProvider) =
        stringPreferencesKey("cloud_account_${provider.name.lowercase()}")

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
