package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.core.files.AppStoragePaths
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pictures sent in a chat, kept next to it so it can still be read and asked about later. */
class ChatPhotos(private val paths: AppStoragePaths) {

    private val folder: File get() = File(paths.filesDir, "assistant")

    suspend fun keep(jpeg: ByteArray): String = withContext(Dispatchers.IO) {
        folder.mkdirs()
        UUID.randomUUID().toString().also { File(folder, it).writeBytes(jpeg) }
    }

    fun file(name: String): File = File(folder, File(name).name)

    suspend fun read(name: String): ByteArray? = withContext(Dispatchers.IO) {
        file(name).takeIf { it.isFile }?.readBytes()
    }

    /** Drops every picture that no chat mentions any more. */
    suspend fun keepOnly(names: Set<String>) = withContext(Dispatchers.IO) {
        folder.listFiles()?.filter { it.name !in names }?.forEach { it.delete() }
        Unit
    }
}
