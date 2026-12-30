package com.drdisagree.teledrive.presentation.activity

import androidx.compose.foundation.layout.RowScope
import com.drdisagree.teledrive.presentation.common.add
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.Activity
import com.drdisagree.teledrive.domain.model.ActivityKind
import com.drdisagree.teledrive.domain.model.TemporaryFile
import com.drdisagree.teledrive.presentation.common.CollectSnackbarMessages
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.presentation.components.LoadingState
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassSnackbarHost
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarItem
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.components.rememberToolbarLift
import com.drdisagree.teledrive.presentation.playlist.BackButton
import com.drdisagree.teledrive.presentation.settings.SettingsSectionTitle
import com.drdisagree.teledrive.presentation.tools.ToolDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.activity_added
import com.drdisagree.teledrive.resources.activity_and_more
import com.drdisagree.teledrive.resources.activity_archived
import com.drdisagree.teledrive.resources.activity_clear
import com.drdisagree.teledrive.resources.activity_clear_action
import com.drdisagree.teledrive.resources.activity_clear_text
import com.drdisagree.teledrive.resources.activity_copied
import com.drdisagree.teledrive.resources.activity_deleted
import com.drdisagree.teledrive.resources.activity_empty
import com.drdisagree.teledrive.resources.activity_empty_text
import com.drdisagree.teledrive.resources.activity_expired
import com.drdisagree.teledrive.resources.activity_folder
import com.drdisagree.teledrive.resources.activity_hidden
import com.drdisagree.teledrive.resources.activity_moved
import com.drdisagree.teledrive.resources.activity_renamed
import com.drdisagree.teledrive.resources.activity_restored
import com.drdisagree.teledrive.resources.activity_tagged
import com.drdisagree.teledrive.resources.activity_title
import com.drdisagree.teledrive.resources.activity_today
import com.drdisagree.teledrive.resources.activity_trashed
import com.drdisagree.teledrive.resources.activity_unarchived
import com.drdisagree.teledrive.resources.activity_undo
import com.drdisagree.teledrive.resources.activity_undone
import com.drdisagree.teledrive.resources.activity_unhidden
import com.drdisagree.teledrive.resources.activity_untagged
import com.drdisagree.teledrive.resources.activity_yesterday
import com.drdisagree.teledrive.resources.files_root_name
import com.drdisagree.teledrive.resources.temporary_keep
import com.drdisagree.teledrive.resources.temporary_section
import com.drdisagree.teledrive.resources.temporary_when
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(onBack: () -> Unit, viewModel: ActivityViewModel = koinViewModel()) {
    val activities by viewModel.activities.collectAsStateWithLifecycle()
    val expiring by viewModel.expiring.collectAsStateWithLifecycle()
    val undoing by viewModel.undoing.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val lifted by rememberToolbarLift(listState)
    val snackbar = remember { SnackbarHostState() }
    var clearing by remember { mutableStateOf(false) }
    CollectSnackbarMessages(viewModel.messages, snackbar)
    if (clearing) ToolDialog(
        title = stringResource(Res.string.activity_clear),
        confirmLabel = stringResource(Res.string.activity_clear_action),
        onConfirm = {
            viewModel.clear()
            clearing = false
        },
        onDismiss = { clearing = false }
    ) { Text(stringResource(Res.string.activity_clear_text)) }

    GlassScaffold(
        snackbarHost = { GlassSnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(lifted),
                title = { GlassToolbarTitle { Text(stringResource(Res.string.activity_title)) } },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (!activities.isNullOrEmpty()) GlassToolbarItem {
                        val label = stringResource(Res.string.activity_clear)
                        IconTooltip(label = label) {
                            IconButton(onClick = { clearing = true }) { Icon(Icons.Filled.DeleteSweep, contentDescription = label) }
                        }
                    }
                }
            )
        }
    ) { padding ->
        val list = activities ?: return@GlassScaffold LoadingState(Modifier.padding(padding))
        if (list.isEmpty() && expiring.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.History,
                title = stringResource(Res.string.activity_empty),
                description = stringResource(Res.string.activity_empty_text),
                modifier = Modifier.padding(padding)
            )
            return@GlassScaffold
        }
        val days = remember(list) { list.groupBy { it.createdAt.toDay() } }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding.add(horizontal = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (expiring.isNotEmpty()) {
                item(key = "expiring") { SettingsSectionTitle(stringResource(Res.string.temporary_section)) }
                items(expiring, key = { "t" + it.file.id }) { ExpiringRow(it, Modifier.animateItem()) { viewModel.keep(it.file.id) } }
            }
            days.forEach { (day, rows) ->
                item(key = "d$day") { SettingsSectionTitle(dayName(day)) }
                items(rows, key = { it.id }) { row ->
                    ActivityRow(row, undoing = undoing == row.id, canUndo = undoing == null, Modifier.animateItem()) { viewModel.undo(row.id) }
                }
            }
        }
    }
}

private fun Long.toDay(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

@Composable
private fun dayName(day: LocalDate): String {
    val today = LocalDate.now()
    return when (day) {
        today -> stringResource(Res.string.activity_today)
        today.minusDays(1) -> stringResource(Res.string.activity_yesterday)
        else -> day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
    }
}

@Composable
private fun RowCard(modifier: Modifier, content: @Composable RowScope.() -> Unit) = Row(
    modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.extraLarge)
        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    content = content
)

@Composable
private fun ActivityRow(activity: Activity, undoing: Boolean, canUndo: Boolean, modifier: Modifier, onUndo: () -> Unit) = RowCard(modifier) {
    Icon(
        activity.kind.icon,
        contentDescription = null,
        tint = if (activity.undone) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary
    )
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        val name = if (activity.count > 1) {
            pluralStringResource(Res.plurals.activity_and_more, activity.count - 1, activity.title, activity.count - 1)
        } else {
            activity.title
        }
        Text(name, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val time = Instant.ofEpochMilli(activity.createdAt).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
        Text(
            "${activity.describe()} · $time",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    when {
        activity.undone -> Text(
            stringResource(Res.string.activity_undone),
            Modifier.padding(end = 8.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        undoing -> CircularProgressIndicator(Modifier.padding(end = 12.dp).size(20.dp), strokeWidth = 2.dp)
        activity.canUndo -> TextButton(onClick = onUndo, enabled = canUndo) { Text(stringResource(Res.string.activity_undo)) }
    }
}

@Composable
private fun Activity.describe(): String {
    val top = stringResource(Res.string.files_root_name)
    return when (kind) {
        ActivityKind.ADDED -> stringResource(Res.string.activity_added)
        ActivityKind.RENAMED -> stringResource(Res.string.activity_renamed, detail.orEmpty())
        ActivityKind.MOVED -> stringResource(Res.string.activity_moved, detail ?: top)
        ActivityKind.COPIED -> stringResource(Res.string.activity_copied, detail ?: top)
        ActivityKind.TRASHED -> stringResource(Res.string.activity_trashed)
        ActivityKind.RESTORED -> stringResource(Res.string.activity_restored)
        ActivityKind.DELETED -> stringResource(Res.string.activity_deleted)
        ActivityKind.FOLDER_CREATED -> stringResource(Res.string.activity_folder)
        ActivityKind.HIDDEN -> stringResource(Res.string.activity_hidden)
        ActivityKind.UNHIDDEN -> stringResource(Res.string.activity_unhidden)
        ActivityKind.ARCHIVED -> stringResource(Res.string.activity_archived)
        ActivityKind.UNARCHIVED -> stringResource(Res.string.activity_unarchived)
        ActivityKind.TAGGED -> stringResource(Res.string.activity_tagged, detail.orEmpty())
        ActivityKind.UNTAGGED -> stringResource(Res.string.activity_untagged, detail.orEmpty())
        ActivityKind.EXPIRED -> stringResource(Res.string.activity_expired)
    }
}

private val ActivityKind.icon: ImageVector
    get() = when (this) {
        ActivityKind.ADDED -> Icons.Filled.Upload
        ActivityKind.RENAMED -> Icons.Filled.DriveFileRenameOutline
        ActivityKind.MOVED -> Icons.AutoMirrored.Filled.DriveFileMove
        ActivityKind.COPIED -> Icons.Filled.ContentCopy
        ActivityKind.TRASHED, ActivityKind.DELETED -> Icons.Filled.DeleteOutline
        ActivityKind.RESTORED -> Icons.Filled.RestoreFromTrash
        ActivityKind.FOLDER_CREATED -> Icons.Filled.CreateNewFolder
        ActivityKind.HIDDEN -> Icons.Filled.VisibilityOff
        ActivityKind.UNHIDDEN -> Icons.Filled.Visibility
        ActivityKind.ARCHIVED -> Icons.Filled.Archive
        ActivityKind.UNARCHIVED -> Icons.Filled.Unarchive
        ActivityKind.TAGGED, ActivityKind.UNTAGGED -> Icons.AutoMirrored.Filled.Label
        ActivityKind.EXPIRED -> Icons.Filled.Timer
    }

@Composable
private fun ExpiringRow(item: TemporaryFile, modifier: Modifier, onKeep: () -> Unit) = RowCard(modifier) {
    Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text(item.file.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            expiryText(item.expiresAt),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    TextButton(onClick = onKeep) { Text(stringResource(Res.string.temporary_keep)) }
}

@Composable
internal fun expiryText(expiresAt: Long): String = stringResource(
    Res.string.temporary_when,
    Instant.ofEpochMilli(expiresAt).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))
)
