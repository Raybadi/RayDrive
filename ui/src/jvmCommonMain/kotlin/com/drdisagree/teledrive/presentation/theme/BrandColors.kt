package com.drdisagree.teledrive.presentation.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.domain.model.ThemeStyle

/** The gradient surfaces of the colorful design. White text stays readable on [start] and [end]. */
@Immutable
data class BrandColors(
    val start: Color,
    val end: Color,
    val glow: Color,
    val accent: Color
) {
    val brush: Brush get() = Brush.linearGradient(listOf(start, end))

    companion object {
        private val Sky = Color(0xFF0369A1)
        private val Royal = Color(0xFF1D4ED8)
        private val Cyan = Color(0xFF38BDF8)
        private val Gold = Color(0xFFFFC94D)
        private const val GLOW_LIFT = 0.45f
        private const val HUE_SHIFT = 28f
        private const val MIN_CONTRAST = 4.6f
        private const val DARKEN_STEP = 0.06f

        /** Null keeps the plain Material surfaces, which the muted palette styles also ask for. */
        fun of(enabled: Boolean, color: ThemeColor?, style: ThemeStyle): BrandColors? {
            if (!enabled) return null
            val custom = color != null && color != ThemeColor.AUTO
            if (custom && (style == ThemeStyle.MONOCHROME || style == ThemeStyle.NEUTRAL)) return null
            if (!custom || color == ThemeColor.BLUE) return BrandColors(Sky, Royal, Cyan, Gold)
            val seed = color.seedColor
            return BrandColors(
                start = seed.readableUnderWhite(),
                end = seed.shiftHue(HUE_SHIFT).readableUnderWhite(),
                glow = lerp(seed, Color.White, GLOW_LIFT),
                accent = Gold
            )
        }

        internal fun contrastWithWhite(color: Color): Float = 1.05f / (color.luminance() + 0.05f)

        private fun Color.readableUnderWhite(): Color {
            var result = this
            while (contrastWithWhite(result) < MIN_CONTRAST) {
                result = lerp(result, Color.Black, DARKEN_STEP)
            }
            return result
        }

        private fun Color.shiftHue(degrees: Float): Color {
            val max = maxOf(red, green, blue)
            val min = minOf(red, green, blue)
            val delta = max - min
            if (delta == 0f) return this
            val hue = 60f * when (max) {
                red -> ((green - blue) / delta).mod(6f)
                green -> (blue - red) / delta + 2f
                else -> (red - green) / delta + 4f
            }
            return Color.hsv((hue + degrees).mod(360f), delta / max, max)
        }
    }
}

val LocalBrandColors = staticCompositionLocalOf<BrandColors?> { null }
