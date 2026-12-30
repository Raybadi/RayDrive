package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.data.local.FileQueryBuilder
import com.drdisagree.teledrive.data.local.entity.FileTextEntity
import com.drdisagree.teledrive.domain.model.ContentFilter
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.FileQuerySpec
import com.drdisagree.teledrive.domain.model.TagColor
import com.drdisagree.teledrive.domain.model.Tags
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TagsAndSearchTest {

    private val harness = SyncHarness()
    private val telegram = harness.telegram
    private val files = harness.database.fileDao()
    private val tags = TagRepositoryImpl(
        harness.database.tagDao(), files, harness.activeChannel, harness.scheduler
    )
    private val sync = harness.newSync()

    @After
    fun tearDown() = harness.close()

    private suspend fun store() {
        telegram.documents = listOf(
            document(20, harness.caption(manifest("a", "IMG_1.jpg", size = 5).copy(mimeType = "image/jpeg"))),
            document(21, harness.caption(manifest("b", "Tax.pdf", size = 50).copy(mimeType = "application/pdf")))
        )
        sync.fullResync()
    }

    private suspend fun find(filter: ContentFilter) =
        files.idList(FileQueryBuilder.buildIds(FileQuerySpec(chatId = TEST_CHAT, content = filter)))

    @Test
    fun `tags travel in the caption and come back on another device`() = runBlocking {
        store()
        tags.addToFiles(listOf("a"), listOf("Bali 2026", "keluarga"))

        val row = files.byId("a")!!
        assertTrue(row.pendingPublish)
        harness.manifestPublisher.publish(row)
        telegram.documents = listOf(document(20, telegram.editedCaptions.getValue(20)))
        files.deleteByIds(listOf("a", "b"))
        sync.fullResync()

        assertEquals(listOf("Bali 2026", "keluarga"), Tags.unpack(files.byId("a")!!.tags))
    }

    @Test
    fun `renaming and deleting a tag reach its files`() = runBlocking {
        store()
        tags.addToFiles(listOf("a", "b"), listOf("Penting"))
        tags.setColor("penting", TagColor.GREEN)
        tags.rename("Penting", "Utama")

        val renamed = tags.observeTags().first().single()
        assertEquals("Utama", renamed.name)
        assertEquals(TagColor.GREEN, renamed.color)
        assertEquals(2, renamed.fileCount)

        tags.delete("Utama")
        assertTrue(tags.observeTags().first().isEmpty())
        assertEquals("", files.byId("a")!!.tags)
    }

    @Test
    fun `search reads names, whole tags and words inside photos`() = runBlocking {
        store()
        tags.addToFiles(listOf("b"), listOf("Work"))
        harness.database.fileTextDao().upsert(FileTextEntity("a", "STRUK BELANJA 100%", 1))

        assertEquals(listOf("a"), find(ContentFilter(terms = listOf("struk"))))
        assertEquals(listOf("a"), find(ContentFilter(terms = listOf("100%"))))
        assertEquals(listOf("b"), find(ContentFilter(terms = listOf("work"))))
        assertEquals(listOf("b"), find(ContentFilter(tags = listOf("work"))))
        assertTrue(find(ContentFilter(tags = listOf("wor"))).isEmpty())
        assertEquals(listOf("b"), find(ContentFilter(extensions = listOf("pdf"), minSizeBytes = 10)))
        assertEquals(
            setOf("a", "b"),
            find(ContentFilter(categories = listOf(FileCategory.IMAGE), literalName = "tax")).toSet()
        )
    }
}
