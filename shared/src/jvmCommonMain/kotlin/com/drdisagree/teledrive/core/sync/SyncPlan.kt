package com.drdisagree.teledrive.core.sync


/** What to do about one path. */
sealed interface SyncStep {
    val path: String

    data class Upload(override val path: String) : SyncStep
    data class NewVersion(override val path: String, val fileId: String) : SyncStep
    data class Download(override val path: String, val fileId: String) : SyncStep

    /** Both sides changed: what is here gets another name and what is on the drive takes its place. */
    data class KeepBoth(override val path: String, val fileId: String) : SyncStep

    /** The same content on both sides, which only has to be noted. */
    data class Link(override val path: String, val fileId: String) : SyncStep
    data class RenameHere(override val path: String, val to: String) : SyncStep
    data class RenameOnDrive(override val path: String, val to: String, val fileId: String) : SyncStep
    data class RemoveHere(override val path: String) : SyncStep
    data class RemoveOnDrive(override val path: String, val fileId: String) : SyncStep
    data class Forget(override val path: String) : SyncStep
}

class LocalFile(val sizeBytes: Long, val hash: String)

/** [hash] is null for files stored before the app kept hashes. [busy] ones are still being uploaded. */
class RemoteFile(val id: String, val sizeBytes: Long, val hash: String?, val busy: Boolean)

class KnownFile(val fileId: String, val sizeBytes: Long, val hash: String)

/**
 * Compares both sides with what they last agreed on. Without that memory nothing is ever removed:
 * a file on one side only is then new, not deleted on the other.
 */
object SyncPlan {

    fun of(
        local: Map<String, LocalFile>,
        remote: Map<String, RemoteFile>,
        known: Map<String, KnownFile>
    ): List<SyncStep> {
        val steps = mutableListOf<SyncStep>()
        val done = HashSet<String>()
        val remotePaths = remote.entries.associate { (path, file) -> file.id to path }

        // Moved on the drive: the same file under another path, while nothing happened here.
        for ((path, item) in known) {
            val to = remotePaths[item.fileId]?.takeIf { it != path } ?: continue
            val here = local[path] ?: continue
            if (here.hash != item.hash || to in local || to in known || path in remote) continue
            steps += SyncStep.RenameHere(path, to)
            done += path
            done += to
        }
        // Moved here: gone at the old path, and the very same content at a new one.
        val fresh = local.filterKeys { it !in known && it !in remote && it !in done }.toMutableMap()
        for ((path, item) in known) {
            if (path in local || path in done) continue
            val there = remote[path]?.takeIf { it.id == item.fileId && !it.busy && !it.changedSince(item) } ?: continue
            val to = fresh.entries.firstOrNull { it.value.hash == item.hash && it.value.sizeBytes == item.sizeBytes }?.key ?: continue
            fresh -= to
            steps += SyncStep.RenameOnDrive(path, to, there.id)
            done += path
            done += to
        }
        for (path in (local.keys + remote.keys + known.keys).sorted()) {
            if (path !in done) step(path, local[path], remote[path], known[path])?.let { steps += it }
        }
        return steps
    }

    private fun step(path: String, here: LocalFile?, there: RemoteFile?, known: KnownFile?): SyncStep? {
        if (there?.busy == true) return null
        if (here == null && there == null) return SyncStep.Forget(path)
        if (known == null) {
            return when {
                there == null -> SyncStep.Upload(path)
                here == null -> SyncStep.Download(path, there.id)
                here.sameAs(there) -> SyncStep.Link(path, there.id)
                else -> SyncStep.KeepBoth(path, there.id)
            }
        }
        val changedHere = here != null && here.hash != known.hash
        // Another file that took the same name counts as a change of this one.
        val changedThere = there != null && (there.id != known.fileId || there.changedSince(known))
        return when {
            here == null -> if (changedThere) SyncStep.Download(path, there!!.id) else SyncStep.RemoveOnDrive(path, there!!.id)
            there == null -> if (changedHere) SyncStep.Upload(path) else SyncStep.RemoveHere(path)
            changedHere && changedThere -> if (here.sameAs(there)) SyncStep.Link(path, there.id) else SyncStep.KeepBoth(path, there.id)
            changedHere -> SyncStep.NewVersion(path, there.id)
            changedThere -> if (here.sameAs(there)) SyncStep.Link(path, there.id) else SyncStep.Download(path, there.id)
            else -> null
        }
    }

    private fun LocalFile.sameAs(there: RemoteFile) = there.hash == hash

    private fun RemoteFile.changedSince(known: KnownFile): Boolean =
        if (hash != null) hash != known.hash else sizeBytes != known.sizeBytes
}
