package com.drdisagree.teledrive.presentation.analysis

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FolderUsage
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.presentation.components.FileThumbnail
import com.drdisagree.teledrive.presentation.components.FolderGlyph
import com.drdisagree.teledrive.presentation.components.chartColor
import com.drdisagree.teledrive.presentation.components.entrance
import com.drdisagree.teledrive.presentation.components.folderTint
import com.drdisagree.teledrive.presentation.components.label
import com.drdisagree.teledrive.presentation.components.rememberEntranceState
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.file_count
import com.drdisagree.teledrive.resources.storage_analysis_empty
import com.drdisagree.teledrive.resources.storage_analysis_no_folders
import com.drdisagree.teledrive.resources.storage_analysis_note
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LargestFiles(files: List<DriveFile>, onOpen: (String) -> Unit) {
    if (files.isEmpty()) {
        EmptyState(
            icon = Icons.Outlined.FolderOff,
            title = stringResource(Res.string.storage_analysis_empty)
        )
        return
    }
    val listState = rememberLazyListState()
    val entrance = rememberEntranceState()
    val biggest = files.first().sizeBytes
    LazyColumn(state = listState, contentPadding = ListPadding, modifier = Modifier.fillMaxSize()) {
        itemsIndexed(files, key = { _, file -> file.id }) { index, file ->
            SizeRow(
                title = file.name,
                detail = file.category.label(),
                sizeBytes = file.sizeBytes,
                biggest = biggest,
                color = file.category.chartColor(),
                onClick = { onOpen(file.id) },
                modifier = Modifier.entrance(entrance, index)
            ) {
                FileThumbnail(
                    file = file,
                    contentDescription = null,
                    modifier = Modifier.size(ICON_TILE).clip(MaterialTheme.shapes.medium)
                )
            }
        }
        item { SizeNote() }
    }
}

@Composable
internal fun FolderSizes(folders: List<FolderUsage>, onOpen: (String) -> Unit) {
    if (folders.isEmpty()) {
        EmptyState(
            icon = Icons.Outlined.FolderOff,
            title = stringResource(Res.string.storage_analysis_no_folders)
        )
        return
    }
    val listState = rememberLazyListState()
    val entrance = rememberEntranceState()
    val biggest = folders.first().totalBytes
    LazyColumn(state = listState, contentPadding = ListPadding, modifier = Modifier.fillMaxSize()) {
        itemsIndexed(folders, key = { _, usage -> usage.folder.id }) { index, usage ->
            val tint = folderTint(usage.folder.icon, usage.folder.id)
            val count = pluralStringResource(Res.plurals.file_count, usage.fileCount, usage.fileCount)
            val parent = usage.path.substringBeforeLast('/', "")
            SizeRow(
                title = usage.folder.name,
                detail = if (parent.isEmpty()) count else "$count · $parent",
                sizeBytes = usage.totalBytes,
                biggest = biggest,
                color = tint,
                onClick = { onOpen(usage.folder.id) },
                modifier = Modifier.entrance(entrance, index)
            ) {
                Box(
                    modifier = Modifier
                        .size(ICON_TILE)
                        .clip(MaterialTheme.shapes.medium)
                        .background(tint.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) { FolderGlyph(icon = usage.folder.icon, seed = usage.folder.id) }
            }
        }
        item { SizeNote() }
    }
}

/** The bar compares with the biggest entry, so differences stay visible in a large drive. */
@Composable
private fun SizeRow(
    title: String,
    detail: String,
    sizeBytes: Long,
    biggest: Long,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading()
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
                Text(text = Formatters.bytes(sizeBytes), style = MaterialTheme.typography.titleSmall)
            }
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                val share = if (biggest <= 0) 0f else sizeBytes.toFloat() / biggest
                Box(
                    Modifier
                        .fillMaxWidth(share.coerceIn(0.02f, 1f))
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(color)
                )
            }
        }
    }
}

@Composable
internal fun SizeNote() {
    Text(
        text = stringResource(Res.string.storage_analysis_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp)
    )
}

internal val ListPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
internal val ICON_TILE = 44.dp
