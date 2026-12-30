package com.drdisagree.teledrive.core.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChecklistTest {

    private val note = "# Belanja\n\n- [ ] Beras\n  - [x] Telur 1 kg\n* [X] Kopi\nJangan lupa tas."

    @Test
    fun `everything but the tasks stays as it was`() {
        assertEquals("# Belanja\n\n- [ ] Beras\n  - [x] Telur 1 kg\n- [x] Kopi\nJangan lupa tas.", Checklist.write(Checklist.read(note)))
        val plain = "- satu\n[ ] bukan\n\n  menjorok  "
        assertEquals(plain, Checklist.write(Checklist.read(plain)))
        assertFalse(Checklist.isIn(plain))
        assertTrue(Checklist.isIn(note))
    }

    @Test
    fun `new tasks come after the last one`() {
        assertTrue(Checklist.add(note, listOf("Gula", " ")).endsWith("- [x] Kopi\n- [ ] Gula\nJangan lupa tas."))
        assertEquals("- [ ] A\n- [ ] B", Checklist.add("", listOf("A", "B")))
        assertEquals("Halo\n\n- [ ] A", Checklist.add("Halo", listOf("A")))
    }

    @Test
    fun `tasks are ticked by name and done ones cleared`() {
        val (marked, found) = Checklist.mark(note, listOf("beras", "tidak ada"), done = true)
        assertEquals(1, found)
        assertTrue("- [x] Beras" in marked)
        assertEquals("# Belanja\n\n- [ ] Beras\nJangan lupa tas.", Checklist.withoutDone(note))
    }
}
