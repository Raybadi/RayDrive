package com.drdisagree.teledrive.core.media

import com.drdisagree.teledrive.core.documents.GrayPhoto
import com.drdisagree.teledrive.data.local.entity.PhotoLookEntity
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import kotlin.math.exp
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoCleanupTest {

    /** Soft shapes with some texture, so there is something to blur. */
    private fun picture(side: Int, seed: Int, soft: Boolean = false): GrayPhoto {
        val random = Random(seed)
        val spots = List(6) { Triple(random.nextDouble(), random.nextDouble(), random.nextDouble()) }
        val raw = Array(side) { y ->
            DoubleArray(side) { x ->
                val light = spots.sumOf { (cx, cy, power) ->
                    val dx = x.toDouble() / side - cx
                    val dy = y.toDouble() / side - cy
                    power * exp(-(dx * dx + dy * dy) * 18)
                }
                (light * 120 + if ((x * 40 / side + y * 40 / side) % 2 == 0) 25 else 0).coerceIn(0.0, 255.0)
            }
        }
        val reach = if (soft) side / 40 else 0
        return GrayPhoto(side, side, ByteArray(side * side) { index ->
            val cx = index % side
            val cy = index / side
            var sum = 0.0
            var count = 0
            for (y in maxOf(0, cy - reach)..minOf(side - 1, cy + reach)) for (x in maxOf(0, cx - reach)..minOf(side - 1, cx + reach)) {
                sum += raw[y][x]
                count++
            }
            (sum / count).toInt().toByte()
        })
    }

    @Test
    fun `a smaller copy looks the same and another photo does not`() {
        val hash = PhotoLook.hash(picture(320, 1))
        assertTrue(PhotoLook.distance(hash, PhotoLook.hash(picture(200, 1))) <= 4)
        assertTrue(PhotoLook.distance(hash, PhotoLook.hash(picture(320, 1, soft = true))) <= 6)
        assertTrue(PhotoLook.distance(hash, PhotoLook.hash(picture(320, 2))) > 10)
    }

    @Test
    fun `a blurred photo is told from a sharp one and a plain one is not judged`() {
        assertTrue(PhotoLook.sharpness(picture(320, 1))!! > 0.7)
        assertTrue(PhotoLook.sharpness(picture(320, 1, soft = true)).let { it == null || it < 0.52 })
        assertNull(PhotoLook.sharpness(GrayPhoto(300, 300, ByteArray(90_000) { (it % 300 / 6).toByte() })))
        assertNull(PhotoLook.sharpness(GrayPhoto(5, 5, ByteArray(25))))
    }

    @Test
    fun `a pale photo is as sharp as a strong one`() {
        val strong = picture(320, 1)
        val pale = GrayPhoto(320, 320, ByteArray(320 * 320) { (100 + strong[it % 320, it / 320] / 3).toByte() })
        assertEquals(PhotoLook.sharpness(strong)!!, PhotoLook.sharpness(pale)!!, 0.1)
    }

    private fun photo(id: String, at: Long, name: String = "$id.jpg", favorite: Boolean = false, size: Long = 100) = DriveFile(
        id = id, folderId = null, name = name, sizeBytes = size, mimeType = "image/jpeg", category = FileCategory.IMAGE,
        localPath = null, contentHash = null, chatId = null, messageId = null, remoteFileId = null, remoteUniqueId = null, isHidden = false,
        isArchived = false, isEncrypted = false, width = null, height = null, durationMs = null, trashedAt = null, backupState = BackupState.BACKED_UP, isFavorite = favorite, createdAt = at, modifiedAt = at, addedAt = at
    )

    private fun look(id: String, hash: Long, sharpness: Double?) = id to PhotoLookEntity(id, hash, sharpness, 0)

    @Test
    fun `the sharpest of a burst is kept and photos of another day are left alone`() {
        val photos = listOf(photo("a", 0), photo("b", 1_000), photo("c", 2_000), photo("d", 100 * DAY))
        val looks = mapOf(look("a", 0b1111, 0.7), look("b", 0b1110, 0.9), look("c", 0b0111, 0.8), look("d", 0b1111, 0.95))
        val found = PhotoCleanup.sort(looks, photos, 100 * DAY)

        assertEquals(listOf(listOf("b", "c", "a")), found.similar.map { group -> group.photos.map { it.id } })
    }

    @Test
    fun `a favorite is never offered as blurred and comes first in its group`() {
        val photos = listOf(photo("a", 0, favorite = true), photo("b", 1_000))
        val looks = mapOf(look("a", 1, 0.2), look("b", 1, 0.3))
        val found = PhotoCleanup.sort(looks, photos, DAY)

        assertEquals("a", found.similar.single().photos.first().id)
        assertEquals(listOf("b"), found.blurred.map { it.id })
    }

    @Test
    fun `a photo that is only known from its preview is not called blurred`() {
        assertTrue(PhotoCleanup.sort(mapOf(look("a", 1, null)), listOf(photo("a", 0)), DAY).blurred.isEmpty())
    }

    @Test
    fun `only old screenshots are offered`() {
        val photos = listOf(
            photo("old", 0, "Screenshot_20260101.png"),
            photo("new", 59 * DAY, "Screenshot_20260301.png"),
            photo("photo", 0, "IMG_1.jpg")
        )
        assertEquals(listOf("old"), PhotoCleanup.sort(emptyMap(), photos, 60 * DAY).screenshots.map { it.id })
    }

    private companion object {
        const val DAY = 24 * 60 * 60_000L
    }
}
