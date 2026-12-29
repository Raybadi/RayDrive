package com.drdisagree.teledrive.core.documents

import org.junit.Assert.assertEquals
import org.junit.Test

class PageRangeTest {

    @Test
    fun `pages keep the written order`() {
        assertEquals(listOf(1, 2, 3, 7, 5), PageRange.parse("1-3, 7,5", 10))
        assertEquals(listOf(3, 2, 1), PageRange.parse("3-1", 3))
        assertEquals(listOf(2), PageRange.parse("2,2", 3))
    }

    @Test
    fun `nonsense and missing pages are refused`() {
        listOf("", "a", "1-", "0", "4", "1-2-3", "-2").forEach { assertEquals(it, null, PageRange.parse(it, 3)) }
    }
}
