package com.drdisagree.teledrive.core.ai

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.drdisagree.teledrive.core.crypto.CredentialCipher
import com.drdisagree.teledrive.domain.model.AiProvider
import kotlin.io.encoding.Base64
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/** The API keys are money, so they are sealed with the cipher that protects the Telegram credentials. */
class AiAccountStore(
    private val dataStore: DataStore<Preferences>,
    private val cipher: CredentialCipher
) {

    /** The account the assistant uses. */
    fun observe(): Flow<AiAccount?> = observeAll().map { it.active }.distinctUntilChanged()

    fun observeAll(): Flow<AiAccounts> = dataStore.data.map(::read).distinctUntilChanged()

    suspend fun get(): AiAccount? = read(dataStore.data.first()).active

    /** Replaces the account of the same provider and starts using it. */
    suspend fun save(account: AiAccount) = change { saved ->
        AiAccounts(saved.all.filterNot { it.provider == account.provider } + account, account.provider)
    }

    suspend fun use(provider: AiProvider) = change { it.copy(using = provider) }

    suspend fun remove(provider: AiProvider) = change { saved ->
        AiAccounts(saved.all.filterNot { it.provider == provider }, saved.using.takeIf { it != provider })
    }

    suspend fun removeAll() {
        dataStore.edit { it.remove(KEY) }
    }

    private suspend fun change(edit: (AiAccounts) -> AiAccounts) {
        dataStore.edit { data ->
            val plain = json.encodeToString(AiAccounts.serializer(), edit(read(data))).encodeToByteArray()
            data[KEY] = Base64.encode(cipher.encrypt(plain))
        }
    }

    private fun read(data: Preferences): AiAccounts {
        val plain = data[KEY]?.let { sealed ->
            runCatching { cipher.decrypt(Base64.decode(sealed)).decodeToString() }.getOrNull()
        } ?: return AiAccounts()
        return runCatching { json.decodeFromString(AiAccounts.serializer(), plain) }.getOrNull()
            // The first release of the assistant kept a single account.
            ?: runCatching { json.decodeFromString(AiAccount.serializer(), plain) }.getOrNull()
                ?.let { AiAccounts(listOf(it), it.provider) }
            ?: AiAccounts()
    }

    private companion object {
        val KEY = stringPreferencesKey("ai_account")
        val json = Json { ignoreUnknownKeys = true }
    }
}
