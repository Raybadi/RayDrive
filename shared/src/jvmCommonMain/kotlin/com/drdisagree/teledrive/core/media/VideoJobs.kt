package com.drdisagree.teledrive.core.media

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.domain.model.DriveFile
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Parts of videos and their sound, always as new files next to the video. */
class VideoJobs(private val fetcher: FileFetcher, private val generated: GeneratedFiles) {

    class NotFetched : Exception("The video could not be fetched")

    suspend fun durationMs(file: DriveFile): Long =
        file.durationMs?.takeIf { it > 0 } ?: withVideo(file) { VideoCutter.durationMs(it) }

    suspend fun cut(file: DriveFile, fromMs: Long, toMs: Long, soundOnly: Boolean, name: String): AppResult<DriveFile> {
        val extension = if (soundOnly) "m4a" else "mp4"
        return generated.save("${name.trim().ifEmpty { file.name.substringBeforeLast('.') }}.$extension", file.folderId) { target ->
            withVideo(file) { source ->
                if (soundOnly) VideoCutter.sound(source, target, fromMs, toMs) else VideoCutter.cut(source, target, fromMs, toMs)
            }
        }
    }

    private suspend fun <T> withVideo(file: DriveFile, use: (File) -> T): T =
        fetcher.withFile(file) { withContext(Dispatchers.IO) { use(it) } } ?: throw NotFetched()
}
