package com.drdisagree.teledrive.presentation.tools

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.presentation.navigation.Route
import com.drdisagree.teledrive.presentation.platform.LocalSoundRecorder
import com.drdisagree.teledrive.presentation.platform.SoundRecorder
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_cancel
import com.drdisagree.teledrive.resources.record_discard
import com.drdisagree.teledrive.resources.record_failed
import com.drdisagree.teledrive.resources.record_name
import com.drdisagree.teledrive.resources.record_name_label
import com.drdisagree.teledrive.resources.record_not_allowed
import com.drdisagree.teledrive.resources.record_pause
import com.drdisagree.teledrive.resources.record_resume
import com.drdisagree.teledrive.resources.record_save
import com.drdisagree.teledrive.resources.record_start
import com.drdisagree.teledrive.resources.record_text
import com.drdisagree.teledrive.resources.record_title
import com.drdisagree.teledrive.resources.recording_prompt
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun RecorderDialog(
    folderId: String?,
    onGo: (Route) -> Unit,
    onDismiss: () -> Unit,
    viewModel: RecorderViewModel = koinViewModel()
) {
    val recorder = LocalSoundRecorder.current ?: return
    val state by recorder.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val suggested = stringResource(
        Res.string.record_name, LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm"))
    )
    var name by rememberSaveable { mutableStateOf(suggested) }
    val ask = stringResource(Res.string.recording_prompt)
    val started = state.recording || state.paused

    ToolDialog(
        title = stringResource(Res.string.record_title),
        confirmLabel = stringResource(if (started) Res.string.record_save else Res.string.record_start),
        canConfirm = !started || name.isNotBlank(),
        dismissLabel = stringResource(if (started) Res.string.record_discard else Res.string.common_cancel),
        onConfirm = {
            if (!started) recorder.start() else scope.launch {
                recorder.stop()?.let { viewModel.save(it, name.trim(), folderId) { id -> onGo(Route.Assistant(ask, id)) } }
                onDismiss()
            }
        },
        onOutside = { if (!started) onDismiss() },
        onDismiss = {
            recorder.discard()
            onDismiss()
        }
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val color = MaterialTheme.colorScheme.error
            val level by animateFloatAsState(if (state.recording) state.level else 0f)
            Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(color.copy(alpha = 0.18f), radius = size.minDimension / 2 * (0.6f + 0.4f * level))
                    drawCircle(color.copy(alpha = if (started) 1f else 0.5f), radius = size.minDimension / 2 * 0.52f)
                }
                Icon(Icons.Filled.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.onError, modifier = Modifier.size(32.dp))
            }
            Text(clock(state.elapsedMs), style = MaterialTheme.typography.headlineMedium)
            if (started) FilledTonalButton(
                onClick = { if (state.paused) recorder.resume() else recorder.pause() },
                shapes = ButtonDefaults.shapes()
            ) {
                Icon(if (state.paused) Icons.Filled.FiberManualRecord else Icons.Filled.Pause, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (state.paused) Res.string.record_resume else Res.string.record_pause))
            }
        }
        if (started) OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(Res.string.record_name_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().dpadExit()
        ) else Text(stringResource(Res.string.record_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
        when (state.problem) {
            SoundRecorder.Problem.NOT_ALLOWED -> Text(stringResource(Res.string.record_not_allowed), color = MaterialTheme.colorScheme.error)
            SoundRecorder.Problem.FAILED -> Text(stringResource(Res.string.record_failed), color = MaterialTheme.colorScheme.error)
            null -> Unit
        }
    }
}

private fun clock(ms: Long): String {
    val seconds = ms / 1000
    val hours = seconds / 3600
    val rest = "%02d:%02d".format(seconds / 60 % 60, seconds % 60)
    return if (hours > 0) "$hours:$rest" else rest
}
