package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.permissions.AppPermission
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.platform.LocalPermissionRequester
import com.drdisagree.teledrive.presentation.platform.LocalTvCaster
import com.drdisagree.teledrive.presentation.platform.TvCaster
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_cancel
import com.drdisagree.teledrive.resources.tv_connected
import com.drdisagree.teledrive.resources.tv_connecting
import com.drdisagree.teledrive.resources.tv_hint
import com.drdisagree.teledrive.resources.tv_keep
import com.drdisagree.teledrive.resources.tv_looking
import com.drdisagree.teledrive.resources.tv_no_network
import com.drdisagree.teledrive.resources.tv_not_allowed
import com.drdisagree.teledrive.resources.tv_not_fetched
import com.drdisagree.teledrive.resources.tv_not_playable
import com.drdisagree.teledrive.resources.tv_not_ready
import com.drdisagree.teledrive.resources.tv_pause
import com.drdisagree.teledrive.resources.tv_play
import com.drdisagree.teledrive.resources.tv_show
import com.drdisagree.teledrive.resources.tv_stop
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ShowOnTvDialog(fileId: String, viewModel: FileToolsViewModel, onDismiss: () -> Unit) {
    val caster = LocalTvCaster.current ?: return
    val state by caster.state.collectAsStateWithLifecycle()
    val file by produceState<DriveFile?>(null, fileId) { value = viewModel.filesOf(listOf(fileId)).firstOrNull() }
    var allowed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { caster.prepare { allowed = true } }
    DisposableEffect(caster, allowed) {
        val looking = if (allowed) caster.look() else null
        onDispose { looking?.close() }
    }
    val connected = state.device != null && !state.connecting
    // Opening this for another file while a TV is on shows that file at once.
    LaunchedEffect(connected, file) {
        val target = file ?: return@LaunchedEffect
        if (connected && state.fileId != target.id) caster.show(target)
    }
    ToolDialog(
        title = stringResource(Res.string.tv_show),
        confirmLabel = stringResource(if (state.device != null) Res.string.tv_stop else Res.string.common_cancel),
        onConfirm = {
            if (state.device != null) caster.stop()
            onDismiss()
        },
        dismissLabel = if (state.device != null) stringResource(Res.string.tv_keep) else null,
        onDismiss = onDismiss
    ) {
        state.problem?.let { Text(stringResource(it.textRes), color = MaterialTheme.colorScheme.error) }
        val device = state.device
        if (device == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(stringResource(Res.string.tv_looking), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.devices.forEach { found ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .clickable { caster.connect(found) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Tv, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(16.dp))
                    Text(found.name, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Text(
                stringResource(Res.string.tv_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Playing(state, device, caster)
        }
    }
}

@Composable
private fun Playing(state: TvCaster.State, device: TvCaster.Device, caster: TvCaster) {
    Text(
        stringResource(if (state.connecting) Res.string.tv_connecting else Res.string.tv_connected, device.name),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (state.connecting) return
    Text(state.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (state.durationMs <= 0) return
    var dragged by remember { mutableStateOf<Float?>(null) }
    Slider(
        value = dragged ?: (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f),
        onValueChange = { dragged = it },
        onValueChangeFinished = {
            dragged?.let { caster.seekTo((it * state.durationMs).toLong()) }
            dragged = null
        }
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = caster::togglePlay) {
            Icon(
                if (state.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = stringResource(if (state.playing) Res.string.tv_pause else Res.string.tv_play)
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            "${Formatters.duration(state.positionMs)} / ${Formatters.duration(state.durationMs)}",
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

private val TvCaster.Problem.textRes: StringResource
    get() = when (this) {
        TvCaster.Problem.NOT_READY -> Res.string.tv_not_ready
        TvCaster.Problem.NO_NETWORK -> Res.string.tv_no_network
        TvCaster.Problem.NOT_ALLOWED -> Res.string.tv_not_allowed
        TvCaster.Problem.NOT_FETCHED -> Res.string.tv_not_fetched
        TvCaster.Problem.NOT_PLAYABLE -> Res.string.tv_not_playable
    }
