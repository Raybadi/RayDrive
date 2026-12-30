package com.drdisagree.teledrive.presentation.assistant

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.StarOutline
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.drdisagree.teledrive.core.ai.AiAction
import com.drdisagree.teledrive.core.ai.AiException
import com.drdisagree.teledrive.core.ai.ChatItem
import com.drdisagree.teledrive.core.ai.StepStatus
import com.drdisagree.teledrive.presentation.common.MarkdownText
import com.drdisagree.teledrive.presentation.components.FileListItem
import com.drdisagree.teledrive.presentation.components.LocalEntranceAnimations
import com.drdisagree.teledrive.presentation.platform.LocalUrlOpener
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import com.drdisagree.teledrive.presentation.theme.LocalBrandColors
import com.drdisagree.teledrive.presentation.tools.rememberTextCopier
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_allow
import com.drdisagree.teledrive.resources.ai_answer_note
import com.drdisagree.teledrive.resources.ai_change_model
import com.drdisagree.teledrive.resources.ai_copy
import com.drdisagree.teledrive.resources.ai_decline
import com.drdisagree.teledrive.resources.ai_declined
import com.drdisagree.teledrive.resources.ai_failed
import com.drdisagree.teledrive.resources.ai_favorite_add
import com.drdisagree.teledrive.resources.ai_favorite_remove
import com.drdisagree.teledrive.resources.ai_files_count
import com.drdisagree.teledrive.resources.ai_more_names
import com.drdisagree.teledrive.resources.ai_retry
import com.drdisagree.teledrive.resources.ai_setup
import com.drdisagree.teledrive.resources.ai_show_all
import com.drdisagree.teledrive.resources.ai_show_less
import com.drdisagree.teledrive.resources.ai_target
import com.drdisagree.teledrive.resources.ai_thinking
import com.drdisagree.teledrive.resources.ai_undo
import com.drdisagree.teledrive.resources.ai_undone
import com.drdisagree.teledrive.resources.autotasks_title
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun QuestionBubble(item: ChatItem.Question, photo: File?, favorite: Boolean, onFavorite: () -> Unit) {
    val brand = LocalBrandColors.current
    val color = if (brand == null) MaterialTheme.colorScheme.onPrimaryContainer else Color.White
    val copy = rememberTextCopier()
    Column(Modifier.fillMaxWidth().padding(start = 48.dp), horizontalAlignment = Alignment.End) {
        val shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 6.dp)
        Column(
            Modifier
                .clip(shape)
                .then(
                    if (brand == null) Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                    else Modifier.background(brand.brush)
                )
        ) {
            photo?.let {
                AsyncImage(
                    model = it,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.padding(4.dp).size(200.dp, 160.dp).clip(RoundedCornerShape(18.dp))
                )
            }
            item.fileName?.let { name ->
                Row(
                    Modifier.padding(start = 14.dp, top = 10.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.InsertDriveFile,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        name, color = color, style = MaterialTheme.typography.labelMedium,
                        maxLines = 1, overflow = TextOverflow.MiddleEllipsis
                    )
                }
            }
            if (item.scheduled) {
                Row(
                    Modifier.padding(start = 14.dp, top = 10.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Schedule, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.autotasks_title), color = color, style = MaterialTheme.typography.labelMedium)
                }
            }
            if (item.text.isNotEmpty()) {
                SelectionContainer {
                    Text(item.text, color = color, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                }
            }
        }
        if (item.text.isNotEmpty()) {
            Row {
                SmallAction(
                    if (favorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    if (favorite) Res.string.ai_favorite_remove else Res.string.ai_favorite_add,
                    onFavorite
                )
                SmallAction(Icons.Filled.ContentCopy, Res.string.ai_copy) { copy(item.text) }
            }
        }
    }
}

@Composable
private fun SmallAction(icon: ImageVector, label: StringResource, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
        Icon(
            icon,
            contentDescription = stringResource(label),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
internal fun AnswerText(item: ChatItem.Answer, fresh: Boolean) {
    val urlOpener = LocalUrlOpener.current
    val copy = rememberTextCopier()
    val shown = revealed(item.text, fresh)
    Row {
        Raybot(Modifier.padding(top = 2.dp).size(28.dp), if (shown < item.text.length) RaybotMood.HAPPY else RaybotMood.IDLE)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            MarkdownText(text = item.text.take(shown), onOpenUrl = urlOpener::open)
            if (shown < item.text.length) return@Column
            Row(verticalAlignment = Alignment.CenterVertically) {
                SmallAction(Icons.Filled.ContentCopy, Res.string.ai_copy) { copy(item.text) }
                item.by?.let {
                    Text(
                        stringResource(Res.string.ai_answer_note, it, (item.text.length / LETTERS_PER_TOKEN).coerceAtLeast(1)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** How many letters to show: a new answer appears word by word, but never keeps the reader waiting. */
@Composable
private fun revealed(text: String, fresh: Boolean): Int {
    val animate = LocalEntranceAnimations.current
    var done by rememberSaveable { mutableStateOf(!fresh || !animate) }
    val shown by produceState(if (done) text.length else 0, text) {
        if (done) return@produceState
        // A dash alone below a line would turn that line into a headline for a moment.
        val words = WORD.findAll(text).filterNot { MARKER.matches(it.value.trim()) }.map { it.range.last + 1 }.toList()
        val perStep = (words.size * STEP_MS / MAX_REVEAL_MS + 1).toInt()
        words.chunked(perStep).forEach {
            value = it.last()
            delay(STEP_MS.milliseconds)
        }
        value = text.length
        done = true
    }
    return if (done) text.length else shown
}

@Composable
internal fun ThinkingRow(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Raybot(Modifier.size(28.dp), RaybotMood.THINKING)
        Spacer(Modifier.width(10.dp))
        val label = stringResource(Res.string.ai_thinking)
        val time = rememberInfiniteTransition(label = "dots")
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .semantics { contentDescription = label },
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            repeat(3) { index ->
                val strength by time.animateFloat(
                    0.25f, 1f,
                    infiniteRepeatable(tween(480), RepeatMode.Reverse, StartOffset(index * 160)),
                    label = "dot"
                )
                Box(
                    Modifier
                        .size(8.dp)
                        .graphicsLayer {
                            alpha = strength
                            translationY = -strength * 3.dp.toPx()
                        }
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                )
            }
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
            StepStatus.RUNNING, StepStatus.WAITING, StepStatus.HELD -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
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
internal fun ApprovalCard(action: AiAction, note: String? = null, onAnswer: (Boolean) -> Unit) {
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
        note?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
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
internal fun ProblemCard(
    item: ChatItem.Problem,
    onRetry: () -> Unit,
    onSetUp: () -> Unit,
    onChangeModel: () -> Unit
) {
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
            if (item.reason != AiException.Reason.NOT_SET_UP) {
                TextButton(onClick = onChangeModel, colors = colors) { Text(stringResource(Res.string.ai_change_model)) }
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
private const val LETTERS_PER_TOKEN = 4
private const val STEP_MS = 32L
private const val MAX_REVEAL_MS = 1_600L
private val WORD = Regex("\\S+\\s*")
private val MARKER = Regex("[-=*+#>|]+")
private const val MAX_EXPANDED = 100
private val NEEDS_SETUP = setOf(
    AiException.Reason.NOT_SET_UP,
    AiException.Reason.KEY_REFUSED,
    AiException.Reason.UNSAFE_ADDRESS
)
