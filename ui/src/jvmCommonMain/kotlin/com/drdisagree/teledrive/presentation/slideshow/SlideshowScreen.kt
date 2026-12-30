package com.drdisagree.teledrive.presentation.slideshow

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_back
import com.drdisagree.teledrive.resources.slideshow_next
import com.drdisagree.teledrive.resources.slideshow_no_music
import com.drdisagree.teledrive.resources.slideshow_nothing
import com.drdisagree.teledrive.resources.slideshow_options
import com.drdisagree.teledrive.resources.slideshow_pause
import com.drdisagree.teledrive.resources.slideshow_play
import com.drdisagree.teledrive.resources.slideshow_previous
import com.drdisagree.teledrive.resources.slideshow_seconds
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Photos one after the other, slowly drifting, with music from a playlist if wanted. */
@Composable
fun SlideshowScreen(onBack: () -> Unit, viewModel: SlideshowViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playlists by viewModel.music.collectAsStateWithLifecycle()
    var controls by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(controls, state.playing, menu) {
        if (controls && state.playing && !menu) {
            delay(HIDE_AFTER_MS.milliseconds)
            controls = false
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(remember { MutableInteractionSource() }, indication = null) { controls = !controls }
    ) {
        AnimatedContent(
            targetState = state.slide,
            transitionSpec = { fadeIn(tween(FADE_MS)) togetherWith fadeOut(tween(FADE_MS)) },
            contentKey = { it?.number },
            modifier = Modifier.fillMaxSize()
        ) { slide ->
            if (slide != null) {
                val drift = remember(slide.number) { Animatable(0f) }
                LaunchedEffect(slide.number) { drift.animateTo(1f, tween((state.seconds + 2) * 1000, easing = LinearEasing)) }
                val side = if (slide.number % 2 == 0) 1f else -1f
                Image(
                    slide.image,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        val zoom = 1f + 0.07f * drift.value
                        scaleX = zoom
                        scaleY = zoom
                        translationX = side * size.width * 0.012f * drift.value
                    }
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (state.finished) {
                        Text(stringResource(Res.string.slideshow_nothing), color = Color.White)
                    } else {
                        CircularProgressIndicator(color = Color.White)
                    }
                }
            }
        }
        AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ControlButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.common_back), onBack)
                    Text(
                        state.slide?.let { "${it.number + 1} / ${state.total}" }.orEmpty(),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                    )
                    Box {
                        ControlButton(Icons.Filled.Tune, stringResource(Res.string.slideshow_options)) { menu = true }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            SECONDS.forEach { seconds ->
                                Choice(stringResource(Res.string.slideshow_seconds, seconds), state.seconds == seconds) { viewModel.setSeconds(seconds) }
                            }
                            HorizontalDivider()
                            Choice(stringResource(Res.string.slideshow_no_music), state.music == null) { viewModel.play(null) }
                            playlists.forEach { playlist -> Choice("♪ ${playlist.name}", state.music == playlist.name) { viewModel.play(playlist) } }
                        }
                    }
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ControlButton(Icons.Filled.SkipPrevious, stringResource(Res.string.slideshow_previous)) { viewModel.go(-1) }
                    ControlButton(
                        if (state.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        stringResource(if (state.playing) Res.string.slideshow_pause else Res.string.slideshow_play),
                        viewModel::toggle
                    )
                    ControlButton(Icons.Filled.SkipNext, stringResource(Res.string.slideshow_next)) { viewModel.go(1) }
                }
            }
        }
    }
}

@Composable
private fun Choice(label: String, chosen: Boolean, onClick: () -> Unit) = DropdownMenuItem(
    text = { Text(label) },
    onClick = onClick,
    trailingIcon = if (chosen) ({ Icon(Icons.Filled.Check, contentDescription = null) }) else null
)

@Composable
private fun ControlButton(icon: ImageVector, label: String, onClick: () -> Unit) = FilledIconButton(
    onClick = onClick,
    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.Black.copy(alpha = 0.5f), contentColor = Color.White)
) { Icon(icon, contentDescription = label) }

private val SECONDS = listOf(3, 5, 8, 15)
private const val FADE_MS = 900
private const val HIDE_AFTER_MS = 3_000L
