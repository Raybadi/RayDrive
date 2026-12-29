package com.drdisagree.teledrive.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

val LocalEntranceAnimations = staticCompositionLocalOf { false }

/** [finished] survives navigation, so going back to a screen or scrolling never replays it. */
@Stable
class EntranceState internal constructor(finished: MutableState<Boolean>) {
    var finished by finished
        internal set
}

@Composable
fun rememberEntranceState(ready: Boolean = true): EntranceState {
    val enabled = LocalEntranceAnimations.current
    val finished = rememberSaveable { mutableStateOf(!enabled) }
    val state = remember(finished) { EntranceState(finished) }
    LaunchedEffect(ready) {
        if (ready && !state.finished) {
            delay(WINDOW_MS.milliseconds)
            state.finished = true
        }
    }
    return state
}

/** Items rise into place one after another; [position] is the order on screen. */
@Composable
fun Modifier.entrance(state: EntranceState, position: Int): Modifier {
    val play = remember { !state.finished }
    if (!play) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            1f,
            tween(DURATION_MS, position.coerceIn(0, MAX_STEPS) * STEP_MS, Decelerate)
        )
    }
    return graphicsLayer {
        val value = progress.value
        alpha = value
        translationY = (1f - value) * RISE.toPx()
        scaleX = START_SCALE + (1f - START_SCALE) * value
        scaleY = scaleX
    }
}

private val Decelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val RISE = 28.dp
private const val START_SCALE = 0.96f
private const val DURATION_MS = 420
private const val STEP_MS = 45
private const val MAX_STEPS = 12
private const val WINDOW_MS = 700
