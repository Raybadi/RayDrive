package com.drdisagree.teledrive.core.search

import com.drdisagree.teledrive.data.local.FileQueryBuilder
import com.drdisagree.teledrive.data.repository.SyncHarness
import com.drdisagree.teledrive.data.repository.TEST_CHAT
import com.drdisagree.teledrive.data.repository.document
import com.drdisagree.teledrive.data.repository.manifest
import com.drdisagree.teledrive.domain.model.ContentFilter
import com.drdisagree.teledrive.domain.model.FileQuerySpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoLabelsTest {

    private val harness = SyncHarness()

    @After
    fun tearDown() = harness.close()

    @Test
    fun `a breed is found as its animal in both languages`() {
        assertEquals("|himalayan|cat|kucing|", PhotoLabels.pack(listOf("Himalayan")))
        assertEquals("", PhotoLabels.pack(emptyList()))
    }

    @Test
    fun `photos are found by what they show but not by half a word`() = runBlocking {
        harness.telegram.documents = listOf(
            document(20, harness.caption(manifest("a", "IMG_1.jpg", size = 5).copy(mimeType = "image/jpeg"))),
            document(21, harness.caption(manifest("b", "IMG_2.jpg", size = 5).copy(mimeType = "image/jpeg")))
        )
        harness.newSync().fullResync()
        val labels = PhotoLabels(harness.database.photoInsightDao(), harness.activeChannel)
        labels.save("a", listOf("Cat", "Couch"))
        labels.save("b", listOf("Vacation", "Beach"))

        suspend fun find(vararg words: String) = harness.database.fileDao().idList(
            FileQueryBuilder.buildIds(FileQuerySpec(chatId = TEST_CHAT, content = ContentFilter(terms = words.toList())))
        )
        assertEquals(listOf("a"), find("kucing"))
        assertEquals(listOf("a"), find("cat"))
        assertEquals(listOf("b"), find("pantai"))
        assertEquals(emptyList<String>(), find("kucing", "pantai"))
        assertEquals(2, labels.observeCount().first())
    }
}
