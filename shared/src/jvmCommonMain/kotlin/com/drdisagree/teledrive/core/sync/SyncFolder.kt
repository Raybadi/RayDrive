package com.drdisagree.teledrive.core.sync

import com.drdisagree.teledrive.core.files.FileNameUtils
import java.io.File
import java.nio.file.Files
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The side of a synced folder that lives on this computer. Whatever it removes can be had back. */
class SyncFolder(val root: File, private val now: () -> Long = System::currentTimeMillis) {

    /** Hidden, so the scan skips it. */
    private val trash = File(root, TRASH)

    fun file(path: String): File {
        val target = File(root, path)
        // Names from the drive must never lead out of the folder.
        require(target.canonicalFile.toPath().startsWith(root.canonicalFile.toPath())) { "Outside the folder" }
        return target
    }

    /** Paths of the files worth syncing. A file that is still being written waits for the next run. */
    fun scan(): Map<String, File> {
        val found = LinkedHashMap<String, File>()
        root.walkTopDown()
            .onEnter { it == root || !isSkipped(it) }
            .filter { it != root && it.isFile && !isSkipped(it) && it.length() > 0 }
            .forEach { found[it.relativeTo(root).invariantSeparatorsPath] = it }
        return found
    }

    fun isSettled(file: File): Boolean = now() - file.lastModified() !in 0 until SETTLE_MS

    private fun isSkipped(file: File): Boolean {
        val name = file.name
        return name.startsWith(".") || name.startsWith("~$") || name.lowercase() in SYSTEM_FILES ||
                name.substringAfterLast('.', "").lowercase() in UNFINISHED || Files.isSymbolicLink(file.toPath())
    }

    /** Puts [content] at [path]; what stood there before goes to the folder's own trash. */
    fun put(path: String, content: File, modifiedAt: Long) {
        val target = file(path)
        target.parentFile?.mkdirs()
        val staged = File.createTempFile(".raydrive-", ".part", target.parentFile)
        try {
            content.copyTo(staged, overwrite = true)
            if (target.exists()) discard(path)
            staged.setLastModified(modifiedAt)
            Files.move(staged.toPath(), target.toPath())
        } finally {
            staged.delete()
        }
    }

    fun discard(path: String) {
        val from = file(path)
        if (!from.exists()) return
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(now()))
        val folder = File(File(trash, day), path).parentFile.apply { mkdirs() }
        val to = File(folder, FileNameUtils.uniqueName(from.name) { File(folder, it).exists() })
        Files.move(from.toPath(), to.toPath())
        dropEmptyAbove(from)
    }

    fun rename(path: String, to: String) {
        val from = file(path)
        val target = file(to)
        target.parentFile?.mkdirs()
        Files.move(from.toPath(), target.toPath())
        dropEmptyAbove(from)
    }

    /** Another free name next to [path], such as "Report (from Laptop, 30 Dec).docx". */
    fun nameBeside(path: String, note: String): String {
        val old = file(path)
        val base = FileNameUtils.baseNameOf(old.name)
        val extension = FileNameUtils.extensionOf(old.name).let { if (it.isEmpty()) "" else ".$it" }
        val wanted = FileNameUtils.sanitize("$base ($note)$extension")
        val free = FileNameUtils.uniqueName(wanted) { File(old.parentFile, it).exists() }
        return path.substringBeforeLast('/', "").let { if (it.isEmpty()) free else "$it/$free" }
    }

    fun emptyOldTrash() {
        trash.listFiles().orEmpty().forEach { day ->
            val at = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(day.name)?.time }.getOrNull() ?: return@forEach
            if (now() - at > KEEP_MS) day.deleteRecursively()
        }
        if (trash.list()?.isEmpty() == true) trash.delete()
    }

    private fun dropEmptyAbove(file: File) {
        var folder = file.parentFile
        while (folder != null && folder != root && folder.list()?.isEmpty() == true) {
            if (!folder.delete()) return
            folder = folder.parentFile
        }
    }

    companion object {
        const val TRASH = ".raydrive-trash"
        private const val SETTLE_MS = 2_000L
        private const val KEEP_MS = 30L * 24 * 60 * 60 * 1000
        private val SYSTEM_FILES = setOf("desktop.ini", "thumbs.db", "icon\r")
        private val UNFINISHED = setOf("tmp", "part", "crdownload", "download", "partial", "swp", "lock")
    }
}
