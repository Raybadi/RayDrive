package com.drdisagree.teledrive.core.media

import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import java.io.File
import java.io.FileOutputStream
import org.mp4parser.muxer.Edit
import org.mp4parser.muxer.Movie
import org.mp4parser.muxer.Track
import org.mp4parser.muxer.builder.DefaultMp4Builder
import org.mp4parser.muxer.container.mp4.MovieCreator
import org.mp4parser.muxer.tracks.ClippedTrack

/** Takes a part of an MP4 or its sound without encoding anything again, so nothing gets worse and it is quick. */
object VideoCutter {

    class NotPossible(message: String) : Exception(message)

    private val KINDS = setOf("mp4", "m4v", "mov", "3gp")

    fun canCut(file: DriveFile): Boolean =
        file.category == FileCategory.VIDEO && file.extension.lowercase() in KINDS

    fun durationMs(source: File): Long = opened(source) { movie ->
        movie.tracks.filter { it.handler in PLAYED }.maxOfOrNull { it.duration * 1000 / it.trackMetaData.timescale } ?: 0
    }

    /**
     * A picture can only start where the whole of it is stored, so the part may begin a moment before
     * [fromMs]. Returns where it really begins.
     */
    fun cut(source: File, target: File, fromMs: Long, toMs: Long): Long = opened(source) { movie ->
        val video = movie.tracks.firstOrNull { it.handler == VIDEO } ?: throw NotPossible("No picture")
        if (toMs <= fromMs) throw NotPossible("Nothing in between")
        val start = pictureBefore(video, fromMs)
        write(movie.tracks.filter { it.handler in PLAYED }, start, toMs, target)
        start
    }

    /** The sound alone, as an M4A. */
    fun sound(source: File, target: File, fromMs: Long, toMs: Long) = opened(source) { movie ->
        val sound = movie.tracks.firstOrNull { it.handler == SOUND } ?: throw NotPossible("No sound")
        write(listOf(sound), fromMs, toMs, target)
    }

    private fun <T> opened(source: File, use: (Movie) -> T): T {
        val movie = try {
            require(beginsLikeVideo(source)) { "Not an MP4" }
            MovieCreator.build(source.path).also { require(it.tracks.isNotEmpty()) }
        } catch (e: Exception) {
            throw NotPossible(e.message ?: "Not an MP4")
        } catch (_: OutOfMemoryError) {
            // A damaged file may claim to hold parts of any size.
            throw NotPossible("Damaged")
        }
        return try {
            use(movie)
        } finally {
            movie.tracks.forEach { runCatching { it.close() } }
        }
    }

    private fun beginsLikeVideo(source: File): Boolean = source.inputStream().use { stream ->
        val head = ByteArray(8)
        stream.read(head) == head.size && head.decodeToString(4, 8) in FIRST_PARTS
    }

    private fun write(tracks: List<Track>, fromMs: Long, toMs: Long, target: File) {
        if (toMs <= fromMs) throw NotPossible("Nothing in between")
        val part = Movie()
        tracks.forEach { track ->
            val scale = track.trackMetaData.timescale
            val (first, end) = samplesBetween(track.sampleDurations, fromMs * scale / 1000, toMs * scale / 1000)
            if (end > first) part.addTrack(ClippedTrack(track, first, end).also { keepInStep(it, track, first) })
        }
        if (part.tracks.isEmpty()) throw NotPossible("Nothing in between")
        FileOutputStream(target).channel.use { DefaultMp4Builder().build(part).writeContainer(it) }
    }

    /** Pictures stored out of order start a little late; without saying so the sound would run ahead. */
    private fun keepInStep(clip: Track, track: Track, first: Long) {
        if (first == 0L) {
            clip.edits.addAll(track.edits)
            return
        }
        var passed = 0L
        val late = track.compositionTimeEntries.orEmpty().firstOrNull { entry ->
            passed += entry.count
            passed > first
        }?.offset ?: 0
        val scale = track.trackMetaData.timescale
        if (late > 0) clip.edits.add(Edit(late.toLong(), scale, 1.0, clip.duration.toDouble() / scale))
    }

    private fun samplesBetween(durations: LongArray, from: Long, to: Long): Pair<Long, Long> {
        var at = 0L
        var first = -1L
        durations.forEachIndexed { index, duration ->
            if (at >= to) return (if (first < 0) index.toLong() else first) to index.toLong()
            if (first < 0 && at + duration > from) first = index.toLong()
            at += duration
        }
        return (if (first < 0) durations.size.toLong() else first) to durations.size.toLong()
    }

    private fun pictureBefore(video: Track, ms: Long): Long {
        // Without a list every picture is whole.
        val whole = video.syncSamples?.takeIf { it.isNotEmpty() } ?: return ms
        val scale = video.trackMetaData.timescale
        val wanted = ms * scale / 1000
        var at = 0L
        var best = 0L
        var next = 0
        video.sampleDurations.forEachIndexed { index, duration ->
            if (at > wanted) return best * 1000 / scale
            if (next < whole.size && whole[next] == index + 1L) {
                best = at
                next++
            }
            at += duration
        }
        return best * 1000 / scale
    }

    private val FIRST_PARTS = setOf("ftyp", "moov", "mdat", "free", "skip", "wide", "pnot")
    private const val VIDEO = "vide"
    private const val SOUND = "soun"
    private val PLAYED = setOf(VIDEO, SOUND)
}
