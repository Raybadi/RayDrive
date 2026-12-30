package com.drdisagree.teledrive.presentation.theme

import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.domain.model.ThemeStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandColorsTest {

    @Test
    fun `white text is readable on every theme color`() {
        (ThemeColor.entries + null).forEach { color ->
            val brand = BrandColors.of(true, color, ThemeStyle.VIBRANT)!!
            listOf(brand.start, brand.end).forEach {
                assertTrue("$color", BrandColors.contrastWithWhite(it) >= 4.5f)
            }
        }
    }

    @Test
    fun `turning the design off or picking a muted style keeps plain surfaces`() {
        assertNull(BrandColors.of(false, ThemeColor.BLUE, ThemeStyle.VIBRANT))
        assertNull(BrandColors.of(true, ThemeColor.RED, ThemeStyle.MONOCHROME))
    }

    @Test
    fun `a folder keeps its hue`() {
        assertEquals(accentIndex("folder-1", 6), accentIndex("folder-1", 6))
        assertTrue((1..200).map { accentIndex("folder-$it", 6) }.toSet() == (0..5).toSet())
    }
}
