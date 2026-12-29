package com.drdisagree.teledrive.presentation.theme

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** A tinted light from the top corners, so a screen does not start on one flat color. */
fun Modifier.brandBackdrop(brand: BrandColors?, base: Color, dark: Boolean): Modifier {
    if (brand == null) return background(base)
    val strength = if (dark) BACKDROP_DARK else BACKDROP_LIGHT
    return background(base).drawBehind {
        val radius = BACKDROP_RADIUS.toPx()
        drawGlow(brand.start.copy(alpha = strength), Offset(0f, 0f), radius)
        drawGlow(brand.end.copy(alpha = strength), Offset(size.width, 0f), radius)
    }
}

/** The brand gradient with a lighter corner, clipped by whatever shape the caller sets. */
fun Modifier.brandHero(brand: BrandColors): Modifier = background(brand.brush).drawBehind {
    drawGlow(
        brand.glow.copy(alpha = HERO_GLOW),
        Offset(size.width, 0f),
        minOf(size.width * 0.55f, HERO_RADIUS.toPx())
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlow(
    color: Color,
    center: Offset,
    radius: Float
) = drawCircle(
    brush = Brush.radialGradient(
        colors = listOf(color, color.copy(alpha = 0f)),
        center = center,
        radius = radius
    ),
    radius = radius,
    center = center
)

/** Material components inside pick up white content without each one taking color parameters. */
@Composable
fun OnBrandTheme(brand: BrandColors, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            primary = Color.White,
            onPrimary = brand.start,
            surfaceContainer = brand.start,
            onSurface = Color.White,
            onSurfaceVariant = Color.White.copy(alpha = 0.92f),
            secondaryContainer = Color.White.copy(alpha = 0.28f),
            outline = Color.White.copy(alpha = 0.6f),
            outlineVariant = Color.White.copy(alpha = 0.6f),
            error = SOFT_ERROR
        ),
        content = content
    )
}

private val BACKDROP_RADIUS = 380.dp
private val HERO_RADIUS = 260.dp
private val SOFT_ERROR = Color(0xFFFFDAD6)
private const val BACKDROP_DARK = 0.30f
private const val BACKDROP_LIGHT = 0.16f
private const val HERO_GLOW = 0.38f
