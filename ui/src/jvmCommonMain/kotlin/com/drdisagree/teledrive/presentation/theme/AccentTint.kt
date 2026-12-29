package com.drdisagree.teledrive.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** The same seed always lands on the same hue, on every device. */
internal fun accentIndex(seed: String, size: Int): Int = seed.hashCode().mod(size)

@Composable
fun accentTint(seed: String): Color = accentTint(accentIndex(seed, Accents.size))

/** Darker on light backgrounds, where the bright hues would wash out. */
@Composable
fun accentTint(position: Int): Color {
    val color = Accents[position.mod(Accents.size)].harmonizedWithPrimary()
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    return if (light) lerp(color, Color.Black, LIGHT_THEME_SHADE) else color
}

private const val LIGHT_THEME_SHADE = 0.28f

private val Accents = listOf(
    ChartPalette.Blue,
    ChartPalette.Amber,
    ChartPalette.Teal,
    ChartPalette.Violet,
    ChartPalette.Rose,
    ChartPalette.Green
)
