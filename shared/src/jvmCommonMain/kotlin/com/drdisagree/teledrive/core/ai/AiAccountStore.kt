package com.drdisagree.teledrive.core.ai

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.drdisagree.teledrive.core.crypto.CredentialCipher
import kotlin.io.encoding.Base64
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/** The API key is money, so it is sealed with the cipher that protects the Telegram credentials. */
class AiAccountStore(
    private val dataStore: DataStore<Preferences>,
    private val cipher: CredentialCipher
) {

    fun observe(): Flow<AiAccount?> = dataStore.data.map(::read).distinctUntilChanged()

    suspend fun get(): AiAccount? = read(dataStore.data.first())

    suspend fun save(account: AiAccount) {
        val plain = json.encodeToString(AiAccount.serializer(), account).encodeToByteArray()
        val sealed = Base64.encode(cipher.encrypt(plain))
        dataStore.edit { it[KEY] = sealed }
    }

    suspend fun remove() {
        dataStore.edit { it.remove(KEY) }
    }

    private fun read(data: Preferences): AiAccount? = data[KEY]?.let { sealed ->
        runCatching {
            json.decodeFromString(
                AiAccount.serializer(),
                cipher.decrypt(Base64.decode(sealed)).decodeToString()
            )
        }.getOrNull()
    }

    private companion object {
        val KEY = stringPreferencesKey("ai_account")
        val json = Json { ignoreUnknownKeys = true }
    }
}
