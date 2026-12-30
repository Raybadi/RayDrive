package com.drdisagree.teledrive.core.ai.tools

import com.drdisagree.teledrive.domain.model.CloudEntry
import com.drdisagree.teledrive.domain.model.CloudProvider

/**
 * Hands the model short names such as f12 instead of 36 character ids: cheaper, and it cannot
 * misspell or invent one that reaches a file it was never shown.
 */
class IdBook {

    private val real = HashMap<String, String>()
    private val short = HashMap<String, String>()
    private val cloud = HashMap<String, Pair<CloudProvider, CloudEntry>>()
    private var next = 1

    @Synchronized
    fun file(id: String): String = name(FILE, id)

    @Synchronized
    fun folder(id: String): String = name(FOLDER, id)

    @Synchronized
    fun playlist(id: String): String = name(PLAYLIST, id)

    @Synchronized
    fun smartFolder(id: String): String = name(SMART, id)

    @Synchronized
    fun rule(id: String): String = name(RULE, id)

    @Synchronized
    fun reminder(id: String): String = name(REMINDER, id)

    @Synchronized
    fun task(id: String): String = name(TASK, id)

    @Synchronized
    fun taskId(name: String): String = realId(TASK, name, "task")

    @Synchronized
    fun activity(id: Long): String = name(ACTIVITY, id.toString())

    @Synchronized
    fun activityId(name: String): Long = realId(ACTIVITY, name, "change").toLong()

    @Synchronized
    fun cloudEntry(provider: CloudProvider, entry: CloudEntry): String =
        "$CLOUD${next++}".also { cloud[it] = provider to entry }

    @Synchronized
    fun fileId(name: String): String = realId(FILE, name, "file")

    /** Null for the top of the drive. */
    @Synchronized
    fun folderId(name: String): String? =
        if (name.lowercase() in ROOTS) null else realId(FOLDER, name, "folder")

    @Synchronized
    fun playlistId(name: String): String = realId(PLAYLIST, name, "playlist")

    @Synchronized
    fun smartFolderId(name: String): String = realId(SMART, name, "smart folder")

    @Synchronized
    fun ruleId(name: String): String = realId(RULE, name, "rule")

    @Synchronized
    fun reminderId(name: String): String = realId(REMINDER, name, "reminder")

    @Synchronized
    fun cloudEntry(name: String): Pair<CloudProvider, CloudEntry> =
        cloud[name] ?: throw ToolException("Unknown cloud id \"$name\". List the cloud folder first.")

    /** What the short names in [text] stand for. Cloud entries are left out, for they do not last. */
    @Synchronized
    fun meanings(text: String): Map<String, String> =
        NAME.findAll(text).map { it.value }.filter { it in real }.associateWith { real.getValue(it) }

    /** Gives things their names again after a restart; the result says how each old name is called now. */
    @Synchronized
    fun renew(meanings: Map<String, String>): Map<String, String> =
        meanings.mapValues { (old, id) -> name(old.first(), id) }

    @Synchronized
    fun clear() {
        real.clear()
        short.clear()
        cloud.clear()
    }

    private fun name(prefix: Char, id: String): String = short.getOrPut("$prefix$id") {
        "$prefix${next++}".also { real[it] = id }
    }

    private fun realId(prefix: Char, name: String, what: String): String =
        real[name.lowercase()]?.takeIf { name.first().lowercaseChar() == prefix }
            ?: throw ToolException("Unknown $what id \"$name\". Use ids from earlier results only.")

    private companion object {
        const val FILE = 'f'
        const val FOLDER = 'd'
        const val PLAYLIST = 'p'
        const val CLOUD = 'c'
        const val SMART = 's'
        const val RULE = 'r'
        const val REMINDER = 'm'
        const val ACTIVITY = 'a'
        const val TASK = 't'
        val NAME = Regex("\\b[a-z]\\d+\\b")
        val ROOTS = setOf("root", "/", "top")
    }
}
