package com.drdisagree.teledrive.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.drdisagree.teledrive.core.crypto.CredentialCipher
import com.drdisagree.teledrive.domain.model.UserPreferences
import java.io.File
import java.lang.reflect.Modifier
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsRoundTripTest {

    private val root = File.createTempFile("settings", "").apply { delete(); mkdirs() }
    private val repository = SettingsRepositoryImpl(
        PreferenceDataStoreFactory.create { File(root, "s.preferences_pb") },
        object : CredentialCipher {
            override fun encrypt(plaintext: ByteArray) = plaintext
            override fun decrypt(ciphertext: ByteArray) = ciphertext
        }
    )

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    /** A switch that is written but not read back would silently turn itself off again. */
    @Test
    fun `every switch keeps its new position`() = runBlocking {
        val fields = UserPreferences::class.java.declaredFields
            .filterNot { Modifier.isStatic(it.modifiers) }.onEach { it.isAccessible = true }
        val flipped = fields.map { field ->
            val value = field.get(UserPreferences())
            if (value is Boolean) !value else value
        }
        val make = UserPreferences::class.java.declaredConstructors.first { it.parameterCount == fields.size }
        make.isAccessible = true
        val wanted = make.newInstance(*flipped.toTypedArray()) as UserPreferences
        repository.update { wanted }

        val read = repository.preferences.first()
        val lost = fields.filter { it.type == Boolean::class.java && it.get(read) != it.get(wanted) }.map { it.name }
        assertEquals(emptyList<String>(), lost)
    }

    @Test
    fun `favorite questions come back in order`() = runBlocking {
        repository.update { it.copy(aiFavorites = listOf("cari\nstruk", "rapikan")) }
        assertEquals(listOf("cari struk", "rapikan"), repository.preferences.first().aiFavorites)
    }
}
