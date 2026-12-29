package com.drdisagree.teledrive.core.automation

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.search.SmartQueryParser
import com.drdisagree.teledrive.data.local.dao.AutomationDao
import com.drdisagree.teledrive.data.local.entity.FileRuleEntity
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.domain.model.ContentFilter
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileQuerySpec
import com.drdisagree.teledrive.domain.model.FileRule
import com.drdisagree.teledrive.domain.model.Tags
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.FileRuleRepository
import com.drdisagree.teledrive.domain.repository.TagRepository
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Files new files away by the user's own rules. Only files added on this device are looked at,
 * because the device a file came from already ran its rules.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class RuleRunner(
    private val dao: AutomationDao,
    private val files: FileRepository,
    private val tags: TagRepository,
    private val parser: SmartQueryParser,
    private val activeChannel: ActiveChannel,
    private val now: () -> Long = System::currentTimeMillis
) : FileRuleRepository {

    private val running = Mutex()

    /** Ids handled a moment ago; a file moved back by hand right away must stay where it was put. */
    private val handled = LinkedHashSet<String>()

    fun start(scope: CoroutineScope): Job = scope.launch {
        activeChannel.observe()
            .flatMapLatest { chatId ->
                combine(dao.observeRules(chatId), dao.observeNewestFile(chatId)) { rules, newest ->
                    rules.filter { it.enabled } to newest
                }
            }
            .distinctUntilChanged()
            .debounce(SETTLE_MS.milliseconds)
            .collect { (rules, newest) ->
                if (rules.isEmpty() || newest == null || rules.all { it.handledThrough >= newest }) return@collect
                try {
                    runNew(rules)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    SafeLog.w(TAG, "Rules could not run", e)
                }
            }
    }

    internal suspend fun runNew(rules: List<FileRuleEntity>): Int = running.withLock {
        val moved = mutableSetOf<String>()
        var changed = 0
        val seen = mutableSetOf<String>()
        rules.forEach { rule ->
            val since = rule.handledThrough - OVERLAP_MS
            val found = find(rule.condition, since).filter { it.id !in handled }
            changed += apply(rule, found, moved)
            seen += found.map { it.id }
            found.maxOfOrNull { it.addedAt }?.let { dao.setHandledThrough(rule.id, it) }
        }
        val newest = dao.observeNewestFile(activeChannel.id()).first() ?: 0
        rules.forEach { dao.setHandledThrough(it.id, newest) }
        handled += seen
        while (handled.size > REMEMBERED) handled.remove(handled.first())
        changed
    }

    private suspend fun find(condition: String, addedAfter: Long?): List<DriveFile> {
        val filter = filterOf(condition) ?: return emptyList()
        return files.listFiles(FileQuerySpec(content = filter, addedAfter = addedAfter))
    }

    private fun filterOf(condition: String): ContentFilter? =
        parser.parse(condition).filter.copy(literalName = null).takeUnless { it.isEmpty }

    /** The first rule that names a folder wins; tags from every rule add up. */
    private suspend fun apply(rule: FileRuleEntity, found: List<DriveFile>, moved: MutableSet<String>): Int {
        val touched = mutableSetOf<String>()
        val target = rule.targetFolderId?.let { files.getFolder(it) }
        if (target != null) {
            val toMove = found.filter { it.folderId != target.id && it.id !in moved }.map { it.id }
            if (toMove.isNotEmpty() && files.moveFiles(toMove, target.id) is AppResult.Success) touched += toMove
            moved += found.map { it.id }
        }
        val wanted = Tags.unpack(rule.tags)
        if (wanted.isNotEmpty()) {
            val untagged = found.filter { file ->
                wanted.any { tag -> file.tags.none { it.equals(tag, ignoreCase = true) } }
            }.map { it.id }
            if (untagged.isNotEmpty()) tags.addToFiles(untagged, wanted)
            touched += untagged
        }
        if (rule.favorite) {
            val plain = found.filterNot { it.isFavorite }.map { it.id }
            if (plain.isNotEmpty()) files.setFilesFavorite(plain, true)
            touched += plain
        }
        return touched.size
    }

    override fun observeRules(): Flow<List<FileRule>> = activeChannel.observe()
        .flatMapLatest { dao.observeRules(it) }
        .map { rows -> rows.map { it.toDomain() } }

    override suspend fun save(rule: FileRule): FileRule {
        val before = rule.id.takeIf { it.isNotEmpty() }?.let { dao.rule(it) }
        val time = now()
        val row = FileRuleEntity(
            id = rule.id.ifEmpty { UUID.randomUUID().toString() },
            chatId = before?.chatId ?: activeChannel.id(),
            condition = rule.condition.trim(),
            targetFolderId = rule.targetFolderId,
            tags = Tags.pack(rule.tags),
            favorite = rule.favorite,
            enabled = rule.enabled,
            // Turning a rule back on must not sweep up everything added while it was off.
            handledThrough = if (before?.enabled == true) before.handledThrough else time,
            createdAt = before?.createdAt ?: time
        )
        dao.upsert(row)
        return row.toDomain()
    }

    override suspend fun delete(id: String) = dao.deleteRule(id)

    override suspend fun matches(condition: String): List<DriveFile> = find(condition, null)

    override suspend fun applyToAll(id: String): Int = running.withLock {
        val rule = dao.rule(id) ?: return 0
        apply(rule, find(rule.condition, null), mutableSetOf())
    }

    private fun FileRuleEntity.toDomain() =
        FileRule(id, condition, targetFolderId, Tags.unpack(tags), favorite, enabled)

    private companion object {
        const val TAG = "RuleRunner"
        const val SETTLE_MS = 3_000L

        /** Files added together can land in the table a little out of order. */
        const val OVERLAP_MS = 60_000L
        const val REMEMBERED = 2_000
    }
}
