package com.drdisagree.teledrive.presentation.assistant

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.drdisagree.teledrive.presentation.components.LocalEntranceAnimations
import com.drdisagree.teledrive.presentation.theme.LocalBrandColors

enum class RaybotMood { IDLE, THINKING, HAPPY }

/** The assistant's face, drawn here so it follows the app's colors and can blink. */
@Composable
fun Raybot(modifier: Modifier = Modifier, mood: RaybotMood = RaybotMood.IDLE) {
    val brand = LocalBrandColors.current
    val scheme = MaterialTheme.colorScheme
    val shell = if (brand == null) SolidColor(scheme.primary) else brand.brush
    val screen = if (brand == null) scheme.onPrimary else Color.White
    val face = if (brand == null) scheme.primary else brand.start
    val spark = brand?.accent ?: scheme.tertiary
    val moving = LocalEntranceAnimations.current
    val time = rememberInfiniteTransition(label = "raybot")
    val blink by time.animateFloat(
        1f, 1f,
        infiniteRepeatable(keyframes {
            durationMillis = 4_200
            1f at 0
            1f at 3_900
            0.1f at 4_020
            1f at 4_200
        }),
        label = "blink"
    )
    val sway by time.animateFloat(
        -1f, 1f, infiniteRepeatable(tween(if (mood == RaybotMood.THINKING) 520 else 1_900), RepeatMode.Reverse), label = "sway"
    )
    Canvas(modifier.aspectRatio(1f)) {
        val unit = size.minDimension / 100f
        val move = if (moving) sway else 0f
        val open = if (moving) blink else 1f
        fun at(x: Float, y: Float) = Offset(x * unit, y * unit)
        fun box(width: Float, height: Float) = Size(width * unit, height * unit)

        // Antenna with a spark that leans with the thought.
        val tip = at(50f + move * 3f, 9f)
        drawLine(shell, at(50f, 24f), tip, strokeWidth = 4f * unit, cap = StrokeCap.Round)
        drawCircle(spark, 6f * unit, tip)
        // Ears.
        drawRoundRect(shell, at(4f, 46f), box(12f, 24f), CornerRadius(6f * unit))
        drawRoundRect(shell, at(84f, 46f), box(12f, 24f), CornerRadius(6f * unit))
        // Head and screen.
        drawRoundRect(shell, at(11f, 22f), box(78f, 70f), CornerRadius(28f * unit))
        drawRoundRect(screen, at(20f, 34f), box(60f, 44f), CornerRadius(20f * unit))
        // Eyes look around while it thinks.
        val look = if (mood == RaybotMood.THINKING) move * 5f else 0f
        listOf(38f, 62f).forEach { x ->
            if (mood == RaybotMood.HAPPY) {
                drawArc(
                    face, 200f, 140f, false, at(x - 6f, 46f), box(12f, 12f),
                    style = Stroke(4.5f * unit, cap = StrokeCap.Round)
                )
            } else {
                val height = 13f * open
                drawRoundRect(face, at(x - 4f + look, 51f - height / 2f), box(8f, height), CornerRadius(4f * unit))
            }
        }
        if (mood != RaybotMood.THINKING) {
            drawArc(
                face, 25f, 130f, false, at(43f, 56f), box(14f, 12f),
                style = Stroke(4f * unit, cap = StrokeCap.Round)
            )
        } else {
            drawRoundRect(face, at(45f, 66f), box(10f, 4f), CornerRadius(2f * unit))
        }
    }
}
