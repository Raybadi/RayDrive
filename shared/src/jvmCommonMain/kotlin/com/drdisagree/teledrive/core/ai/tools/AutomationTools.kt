package com.drdisagree.teledrive.core.ai.tools

import com.drdisagree.teledrive.core.ai.AiAction
import com.drdisagree.teledrive.core.ai.AiActionKind
import com.drdisagree.teledrive.core.ai.AiRisk
import com.drdisagree.teledrive.core.transfer.BackupHealth
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.FileRule
import com.drdisagree.teledrive.domain.model.Reminder
import com.drdisagree.teledrive.domain.model.ReminderRepeat
import com.drdisagree.teledrive.domain.model.SmartFolder
import com.drdisagree.teledrive.domain.model.Tags
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.FileRuleRepository
import com.drdisagree.teledrive.domain.repository.ReminderRepository
import com.drdisagree.teledrive.domain.repository.SmartFolderRepository
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Smart folders, rules, reminders and the check of what is stored. */
class AutomationTools(
    private val smartFolders: SmartFolderRepository,
    private val rules: FileRuleRepository,
    private val reminders: ReminderRepository,
    private val health: BackupHealth,
    private val files: FileRepository,
    private val select: FileSelector
) {

    private val ids get() = select.ids

    fun all(): List<AppTool> = listOf(
        listAutomation(), editSmartFolder(), editRule(), setReminder(), removeReminder(), checkBackup()
    )

    private fun listAutomation() = tool(
        "list_automation", "Every smart folder, automatic rule and reminder with its id."
    ) {
        Prepared(AiAction(AiActionKind.CHECK_APP)) {
            ToolOutput(buildJsonObject {
                put("smart_folders", buildJsonArray {
                    smartFolders.observeSmartFolders().first().forEach { folder ->
                        add(buildJsonObject {
                            put("id", ids.smartFolder(folder.id))
                            put("name", folder.name)
                            put("search", folder.query)
                            folder.tag?.let { put("tag", it) }
                            folder.category?.let { put("type", it.name.lowercase()) }
                        })
                    }
                })
                put("rules", buildJsonArray { rules.observeRules().first().forEach { add(describe(it)) } })
                put("reminders", buildJsonArray {
                    reminders.observeReminders().first().filter { files.getFile(it.fileId) != null }.forEach { reminder ->
                        add(buildJsonObject {
                            put("id", ids.reminder(reminder.id))
                            put("file_id", ids.file(reminder.fileId))
                            put("file", reminder.fileName)
                            put("note", reminder.note)
                            put("due", FileSelector.day(reminder.dueAt))
                            put("days_before", reminder.daysBefore)
                            put("repeats", reminder.repeats.name.lowercase())
                        })
                    }
                })
            }.toString())
        }
    }

    private suspend fun describe(rule: FileRule): JsonObject = buildJsonObject {
        put("id", ids.rule(rule.id))
        put("when", rule.condition)
        rule.targetFolderId?.let { put("move_to", select.pathOf(it)) }
        put("tags", JsonArray(rule.tags.map(::JsonPrimitive)))
        put("favorite", rule.favorite)
        put("on", rule.enabled)
    }

    private fun editSmartFolder() = tool(
        "edit_smart_folder",
        "Create, change or delete a smart folder: a saved search on the home screen that always shows what " +
                "matches right now.",
        {
            text("smart_folder_id", "An existing one to change")
            text("name", "Name")
            text("search", SEARCH_WORDS)
            choice("type", "Only this kind of file", FileCategory.entries.map { it.name.lowercase() })
            text("tag", "Only files with this tag")
            flag("delete", "true to delete it; the files stay")
        }
    ) { args ->
        val old = args.text("smart_folder_id")?.let { name ->
            smartFolders.smartFolder(ids.smartFolderId(name)) ?: throw ToolException("That smart folder is gone.")
        }
        if (args.flag("delete") == true) {
            old ?: throw ToolException("Say which smart folder with smart_folder_id.")
            return@tool Prepared(
                AiAction(AiActionKind.SMART_FOLDER, names = listOf(old.name), target = REMOVED), AiRisk.CHANGE
            ) {
                smartFolders.delete(old.id)
                ToolOutput("Deleted.", undo = { smartFolders.save(old) })
            }
        }
        val folder = SmartFolder(
            id = old?.id.orEmpty(),
            name = args.text("name") ?: old?.name ?: args.text("search") ?: args.text("tag") ?: throw ToolException("Give it a name."),
            query = args.text("search") ?: old?.query.orEmpty(),
            category = args.text("type")?.let { type -> FileCategory.entries.firstOrNull { it.name.equals(type, ignoreCase = true) } }
                ?: old?.category,
            tag = args.text("tag")?.trimStart('#') ?: old?.tag
        )
        if (folder.query.isEmpty() && folder.category == null && folder.tag == null) {
            throw ToolException("Say what belongs in it with search, type or tag.")
        }
        Prepared(AiAction(AiActionKind.SMART_FOLDER, names = listOf(folder.name)), AiRisk.CHANGE) {
            val saved = smartFolders.save(folder)
            ToolOutput("Saved as ${ids.smartFolder(saved.id)}.", undo = {
                if (old == null) smartFolders.delete(saved.id) else smartFolders.save(old)
            })
        }
    }

    private fun editRule() = tool(
        "edit_rule",
        "Create, change or delete an automatic rule: files added to the drive from now on that match are moved, " +
                "tagged or made favorite by themselves.",
        {
            text("rule_id", "An existing rule to change")
            text("when", SEARCH_WORDS)
            text("to_folder_id", "Folder to move them to")
            texts("tags", "Tags to put on them")
            flag("favorite", "Make them favorites")
            flag("on", "false switches the rule off")
            flag("also_existing", "true also handles matching files that are already in the drive, once")
            flag("delete", "true deletes the rule; files stay as they are")
        }
    ) { args ->
        val old = args.text("rule_id")?.let { name ->
            val id = ids.ruleId(name)
            rules.observeRules().first().firstOrNull { it.id == id } ?: throw ToolException("That rule is gone.")
        }
        if (args.flag("delete") == true) {
            old ?: throw ToolException("Say which rule with rule_id.")
            return@tool Prepared(
                AiAction(AiActionKind.RULE, names = listOf(old.condition), target = REMOVED), AiRisk.CHANGE
            ) {
                rules.delete(old.id)
                ToolOutput("Deleted.", undo = { rules.save(old) })
            }
        }
        val rule = FileRule(
            id = old?.id.orEmpty(),
            condition = args.text("when") ?: old?.condition ?: throw ToolException("Say which files with \"when\"."),
            targetFolderId = args.text("to_folder_id")?.let(ids::folderId) ?: old?.targetFolderId,
            tags = args.texts("tags").map { it.trimStart('#') }.ifEmpty { old?.tags.orEmpty() },
            favorite = args.flag("favorite") ?: old?.favorite ?: false,
            enabled = args.flag("on") ?: old?.enabled ?: true
        )
        if (!rule.doesSomething) throw ToolException("Say what to do: a folder below the top, tags or favorite.")
        if (rule.targetFolderId?.let { files.getFolder(it)?.isTrashed != false } == true) {
            throw ToolException("The target folder is gone.")
        }
        val fits = rules.matches(rule.condition).size
        val sweep = args.flag("also_existing") == true
        Prepared(
            AiAction(
                AiActionKind.RULE,
                fits.takeIf { sweep },
                listOf(rule.condition),
                (listOfNotNull(rule.targetFolderId?.let { select.pathOf(it) }) + rule.tags.map { "#$it" }).joinToString(" ")
            ),
            // Sweeping through the drive touches many files at once and cannot be taken back in one step.
            if (sweep && fits > 0) AiRisk.CONFIRM else AiRisk.CHANGE
        ) {
            val saved = rules.save(rule)
            val changed = if (sweep) rules.applyToAll(saved.id) else null
            ToolOutput(
                "Saved as ${ids.rule(saved.id)}. $fits files in the drive fit it now." +
                        changed?.let { " $it were changed." }.orEmpty(),
                undo = if (sweep) {
                    null
                } else {
                    { if (old == null) rules.delete(saved.id) else rules.save(old) }
                }
            )
        }
    }

    private fun setReminder() = tool(
        "set_reminder",
        "Remind the user about a file on a day, such as a passport that runs out or a bill to pay. The " +
                "notification comes in the morning. Read the date from the document if the user wants that.",
        {
            text("file_id", "The file it is about; not needed when changing one")
            text("reminder_id", "An existing reminder to change")
            text("date", "The day it is due, YYYY-MM-DD")
            text("note", "What it is about, short, in the user's language")
            number("days_before", "How many days earlier to notify; default 0")
            choice("repeats", "Default never", ReminderRepeat.entries.map { it.name.lowercase() })
        }
    ) { args ->
        val old = args.text("reminder_id")?.let(::reminderNamed)?.invoke()
        val file = files.getFile(old?.fileId ?: ids.fileId(args.need("file_id")))?.takeIf { !it.isTrashed && !it.isHidden }
            ?: throw ToolException("That file is gone.")
        val reminder = Reminder(
            id = old?.id.orEmpty(),
            fileId = file.id,
            fileName = file.name,
            note = args.text("note") ?: old?.note.orEmpty(),
            dueAt = args.day("date") ?: old?.dueAt ?: throw ToolException("Missing \"date\"."),
            daysBefore = args.number("days_before")?.toInt() ?: old?.daysBefore ?: 0,
            repeats = args.text("repeats")?.let { value -> ReminderRepeat.entries.firstOrNull { it.name.equals(value, ignoreCase = true) } }
                ?: old?.repeats ?: ReminderRepeat.NEVER
        )
        Prepared(
            AiAction(AiActionKind.REMINDER, names = listOf(file.name), target = FileSelector.day(reminder.dueAt)),
            AiRisk.CHANGE
        ) {
            val saved = reminders.save(reminder)
            ToolOutput("Saved as ${ids.reminder(saved.id)}.", undo = {
                if (old == null) reminders.delete(saved.id) else reminders.save(old)
            })
        }
    }

    private fun reminderNamed(name: String): suspend () -> Reminder = {
        val id = ids.reminderId(name)
        reminders.observeReminders().first().firstOrNull { it.id == id } ?: throw ToolException("That reminder is gone.")
    }

    private fun removeReminder() = tool(
        "finish_reminder",
        "Mark a reminder as done, which moves a repeating one to its next date, or delete it.",
        {
            text("reminder_id", "From list_automation", need = true)
            flag("delete", "true deletes it even if it repeats")
        }
    ) { args ->
        val reminder = reminderNamed(args.need("reminder_id"))()
        Prepared(AiAction(AiActionKind.REMINDER, names = listOf(reminder.fileName), target = REMOVED), AiRisk.CHANGE) {
            if (args.flag("delete") == true) reminders.delete(reminder.id) else reminders.complete(reminder.id)
            ToolOutput("Done.", undo = { reminders.save(reminder) })
        }
    }

    private fun checkBackup() = tool(
        "check_backup",
        "Check that files are really still stored in Telegram. Missing ones are uploaded again from this device " +
                "where possible. Starts with files that were not checked for the longest time.",
        { number("limit", "Files to check, at most $MAX_CHECKED; default 200") }
    ) { args ->
        val limit = args.number("limit")?.toInt()?.coerceIn(1, MAX_CHECKED) ?: 200
        Prepared(AiAction(AiActionKind.CHECK_BACKUP), AiRisk.CHANGE) {
            val result = health.check(limit, samples = 5) ?: throw ToolException("Telegram cannot be reached right now.")
            ToolOutput(
                "Checked ${result.done} files: ${result.repaired} were missing and are being uploaded again, " +
                        "${result.lost} are lost because no copy is on this device."
            )
        }
    }

    companion object {
        /** Stands in for a target when something is taken away. */
        const val REMOVED = "×"
        private const val MAX_CHECKED = 1_000
        private const val SEARCH_WORDS = "Which files, in short search words the app understands, in English or " +
                "Indonesian: kinds (photo, video, pdf), names, #tag, sizes (> 10 MB), dates (last month, 2025), " +
                "favorite. For example \"pdf invoice\" or \"foto #bali 2025\""
    }
}
