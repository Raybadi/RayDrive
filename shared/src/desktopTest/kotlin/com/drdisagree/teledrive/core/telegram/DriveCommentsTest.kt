package com.drdisagree.teledrive.core.telegram

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveCommentsTest {

    @Test
    fun `a comment is found again by its file only`() {
        val message = DriveComments.compose("file-1", "Slides.pptx", "  Halaman 3 salah\n\nTolong cek ")
        assertEquals("Halaman 3 salah\n\nTolong cek", DriveComments.textFor("file-1", message))
        assertNull(DriveComments.textFor("file-2", message))
        assertNull(DriveComments.textFor("file-1", "just talking"))
        assertTrue(DriveComments.tagOf("file-1").matches(Regex("#rd[0-9a-f]{16}")))
    }

    @Test
    fun `the link lives next to the marker of the drive`() {
        val first = DriveComments.withLink("Files\n#teledrive-storage", "https://t.me/+abc")
        assertEquals("https://t.me/+abc", DriveComments.linkIn(first))
        val next = DriveComments.withLink(first, "https://t.me/+xyz")
        assertEquals("https://t.me/+xyz", DriveComments.linkIn(next))
        assertTrue("#teledrive-storage" in next && "+abc" !in next)
        assertNull(DriveComments.linkIn("Files\n#teledrive-storage"))
    }
}
