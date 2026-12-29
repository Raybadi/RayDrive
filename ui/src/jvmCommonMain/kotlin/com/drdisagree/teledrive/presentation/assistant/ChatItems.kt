package com.drdisagree.teledrive.presentation.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.ai.AiAction
import com.drdisagree.teledrive.core.ai.AiException
import com.drdisagree.teledrive.core.ai.ChatItem
import com.drdisagree.teledrive.core.ai.StepStatus
import com.drdisagree.teledrive.presentation.common.MarkdownText
import com.drdisagree.teledrive.presentation.components.FileListItem
import com.drdisagree.teledrive.presentation.platform.LocalUrlOpener
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import com.drdisagree.teledrive.presentation.theme.LocalBrandColors
import com.drdisagree.teledrive.presentation.tools.rememberTextCopier
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_allow
import com.drdisagree.teledrive.resources.ai_copy
import com.drdisagree.teledrive.resources.ai_decline
import com.drdisagree.teledrive.resources.ai_declined
import com.drdisagree.teledrive.resources.ai_failed
import com.drdisagree.teledrive.resources.ai_files_count
import com.drdisagree.teledrive.resources.ai_more_names
import com.drdisagree.teledrive.resources.ai_retry
import com.drdisagree.teledrive.resources.ai_setup
import com.drdisagree.teledrive.resources.ai_show_all
import com.drdisagree.teledrive.resources.ai_show_less
import com.drdisagree.teledrive.resources.ai_target
import com.drdisagree.teledrive.resources.ai_undo
import com.drdisagree.teledrive.resources.ai_undone
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun QuestionBubble(text: String) {
    val brand = LocalBrandColors.current
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        val shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 6.dp)
        Text(
            text,
            color = if (brand == null) MaterialTheme.colorScheme.onPrimaryContainer else Color.White,
            modifier = Modifier
                .padding(start = 48.dp)
                .clip(shape)
                .then(
                    if (brand == null) Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                    else Modifier.background(brand.brush)
                )
                .padding(horizontal = 16.dp, vertical = 10.dp)
        )
    }
}

@Composable
internal fun AnswerText(text: String) {
    val urlOpener = LocalUrlOpener.current
    val copy = rememberTextCopier()
    Column {
        MarkdownText(text = text, onOpenUrl = urlOpener::open)
        IconButton(onClick = { copy(text) }, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.Filled.ContentCopy,
                contentDescription = stringResource(Res.string.ai_copy),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
internal fun StepRow(step: ChatItem.Step, onUndo: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .heightIn(min = 44.dp)
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (step.status) {
            StepStatus.RUNNING, StepStatus.WAITING -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            StepStatus.DONE -> Icon(
                Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )

            StepStatus.FAILED -> Icon(
                Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )

            StepStatus.DECLINED -> Icon(Icons.Filled.Block, contentDescription = null, tint = muted, modifier = Modifier.size(18.dp))
            StepStatus.UNDONE -> Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = muted, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(headline(step.action), style = MaterialTheme.typography.bodyMedium)
            val note = when (step.status) {
                StepStatus.FAILED -> stringResource(Res.string.ai_failed)
                StepStatus.DECLINED -> stringResource(Res.string.ai_declined)
                StepStatus.UNDONE -> stringResource(Res.string.ai_undone)
                else -> listOfNotNull(
                    step.action.targetLabel(),
                    step.action.names.joinToString().ifEmpty { null }
                ).joinToString(" · ").ifEmpty { null }
            }
            note?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (step.canUndo && step.status == StepStatus.DONE) {
            TextButton(onClick = onUndo) { Text(stringResource(Res.string.ai_undo)) }
        }
    }
}

/** Shows exactly what will be touched, taken from the call itself and not from what the model says about it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ApprovalCard(action: AiAction, onAnswer: (Boolean) -> Unit) {
    val serious = action.kind.serious
    val accent = if (serious) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.5.dp, accent.copy(alpha = 0.6f), MaterialTheme.shapes.extraLarge)
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (serious) Icons.Filled.Warning else Icons.Filled.TouchApp,
                contentDescription = null,
                tint = accent
            )
            Spacer(Modifier.width(10.dp))
            Text(headline(action), style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(8.dp))
        action.names.forEach { name ->
            Text(
                "• $name",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        val more = (action.count ?: 0) - action.names.size
        if (more > 0 && action.names.isNotEmpty()) {
            Text(
                stringResource(Res.string.ai_more_names, more),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        action.targetLabel()?.let {
            Spacer(Modifier.height(4.dp))
            Text(
                if (action.kind.goesSomewhere) stringResource(Res.string.ai_target, it) else it,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onAnswer(true) },
                shapes = ButtonDefaults.shapes(),
                colors = if (serious) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) { Text(stringResource(Res.string.ai_allow)) }
            OutlinedButton(onClick = { onAnswer(false) }, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.ai_decline))
            }
        }
    }
}

@Composable
private fun headline(action: AiAction): String {
    val title = stringResource(action.kind.titleRes)
    val count = action.count ?: return title
    return title + " · " + stringResource(Res.string.ai_files_count, count)
}

@Composable
internal fun ProblemCard(item: ChatItem.Problem, onRetry: () -> Unit, onSetUp: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 4.dp)
    ) {
        Text(item.reason.label(item.detail), color = MaterialTheme.colorScheme.onErrorContainer)
        Row {
            val colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer)
            TextButton(onClick = onRetry, colors = colors) { Text(stringResource(Res.string.ai_retry)) }
            if (item.reason in NEEDS_SETUP) {
                TextButton(onClick = onSetUp, colors = colors) { Text(stringResource(Res.string.ai_setup)) }
            }
        }
    }
}

@Composable
internal fun FoundFiles(
    ids: List<String>,
    viewModel: AssistantViewModel,
    onOpenFile: (String, PreviewSequence) -> Unit
) {
    val files by remember(ids) { viewModel.observeFiles(ids) }.collectAsStateWithLifecycle(emptyList())
    var expanded by rememberSaveable { mutableStateOf(false) }
    if (files.isEmpty()) return
    val shown = if (expanded) files.take(MAX_EXPANDED) else files.take(COLLAPSED)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(6.dp)
    ) {
        shown.forEach { file ->
            FileListItem(
                file = file,
                selected = false,
                selectionMode = false,
                onClick = { onOpenFile(file.id, viewModel.sequenceOf(files.map { it.id })) },
                onLongClick = {}
            )
        }
        if (files.size > COLLAPSED) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(
                    if (expanded) stringResource(Res.string.ai_show_less)
                    else stringResource(Res.string.ai_show_all, files.size)
                )
            }
        }
    }
}

private const val COLLAPSED = 4
private const val MAX_EXPANDED = 100
private val NEEDS_SETUP = setOf(
    AiException.Reason.NOT_SET_UP,
    AiException.Reason.KEY_REFUSED,
    AiException.Reason.MODEL_MISSING,
    AiException.Reason.UNSAFE_ADDRESS
)
