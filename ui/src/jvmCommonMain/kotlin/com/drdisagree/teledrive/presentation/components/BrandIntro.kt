package com.drdisagree.teledrive.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.theme.BrandColors
import com.drdisagree.teledrive.presentation.theme.brandHero
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.raydrive_logo
import com.drdisagree.teledrive.resources.raydrive_wordmark
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

/** Plays over the first screen while it loads behind; a tap skips the rest. */
@Composable
internal fun BrandIntro(brand: BrandColors, onFinished: () -> Unit) {
    val logo = remember { Animatable(0f) }
    val wordmark = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch { logo.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) }
        wordmark.animateTo(1f, tween(WORDMARK_MS, WORDMARK_DELAY_MS, FastOutSlowInEasing))
        exit.animateTo(1f, tween(EXIT_MS, HOLD_MS, FastOutSlowInEasing))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - exit.value }
            .brandHero(brand)
            .pointerInput(Unit) { detectTapGestures { onFinished() } },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(Res.drawable.raydrive_logo),
                contentDescription = null,
                modifier = Modifier
                    .size(LOGO_SIZE)
                    .graphicsLayer {
                        val scale = 0.6f + 0.4f * logo.value + 0.12f * exit.value
                        scaleX = scale
                        scaleY = scale
                        alpha = logo.value.coerceIn(0f, 1f)
                    }
                    .clip(RoundedCornerShape(28.dp))
            )
            Spacer(Modifier.height(20.dp))
            Image(
                painter = painterResource(Res.drawable.raydrive_wordmark),
                contentDescription = null,
                modifier = Modifier
                    .height(34.dp)
                    .graphicsLayer {
                        alpha = wordmark.value
                        translationY = (1f - wordmark.value) * 16.dp.toPx()
                    }
            )
        }
    }
}

private val LOGO_SIZE = 104.dp
private const val WORDMARK_MS = 320
private const val WORDMARK_DELAY_MS = 140
private const val HOLD_MS = 180
private const val EXIT_MS = 260
