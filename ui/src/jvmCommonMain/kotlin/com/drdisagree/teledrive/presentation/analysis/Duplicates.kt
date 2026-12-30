package com.drdisagree.teledrive.presentation.analysis

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.DuplicateGroup
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.presentation.components.FileThumbnail
import com.drdisagree.teledrive.presentation.components.entrance
import com.drdisagree.teledrive.presentation.components.rememberEntranceState
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.duplicates_exact
import com.drdisagree.teledrive.resources.duplicates_keep
import com.drdisagree.teledrive.resources.duplicates_possible
import com.drdisagree.teledrive.resources.duplicates_possible_hint
import com.drdisagree.teledrive.resources.duplicates_select_all
import com.drdisagree.teledrive.resources.duplicates_trash_action
import com.drdisagree.teledrive.resources.storage_analysis_no_duplicates
import com.drdisagree.teledrive.resources.storage_analysis_no_duplicates_hint
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Duplicates(
    state: StorageAnalysisUiState,
    onToggle: (String) -> Unit,
    onToggleAll: () -> Unit,
    onOpenFile: (String) -> Unit,
    onTrash: () -> Unit
) {
    if (state.duplicates.isEmpty()) {
        EmptyState(
            icon = Icons.Outlined.ContentCopy,
            title = stringResource(Res.string.storage_analysis_no_duplicates),
            description = stringResource(Res.string.storage_analysis_no_duplicates_hint)
        )
        return
    }
    val entrance = rememberEntranceState()
    val exactCopies = state.exactCopies
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = ListPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (exactCopies.isNotEmpty()) {
                item(key = "all") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .toggleable(
                                value = state.selection.containsAll(exactCopies),
                                role = Role.Checkbox,
                                onValueChange = { onToggleAll() }
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(Res.string.duplicates_select_all),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        Checkbox(
                            checked = state.selection.containsAll(exactCopies),
                            onCheckedChange = null
                        )
                    }
                }
            }
            itemsIndexed(state.duplicates, key = { _, group -> group.keep.id }) { index, group ->
                DuplicateCard(
                    group = group,
                    selection = state.selection,
                    onToggle = onToggle,
                    onOpenFile = onOpenFile,
                    modifier = Modifier.entrance(entrance, index)
                )
            }
            item(key = "note") { SizeNote() }
        }
        if (state.selection.isNotEmpty()) {
            Button(
                onClick = onTrash,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) {
                Text(
                    stringResource(
                        Res.string.duplicates_trash_action,
                        Formatters.bytes(state.selectedBytes)
                    )
                )
            }
        }
    }
}

@Composable
private fun DuplicateCard(
    group: DuplicateGroup,
    selection: Set<String>,
    onToggle: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Text(
                text = stringResource(
                    if (group.exact) Res.string.duplicates_exact else Res.string.duplicates_possible
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            if (!group.exact) {
                Text(
                    text = stringResource(Res.string.duplicates_possible_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
            Spacer(Modifier.height(4.dp))
            DuplicateRow(group.keep, { onOpenFile(group.keep.id) }) {
                Text(
                    text = stringResource(Res.string.duplicates_keep),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            group.copies.forEach { file ->
                DuplicateRow(file, { onOpenFile(file.id) }) {
                    Checkbox(checked = file.id in selection, onCheckedChange = { onToggle(file.id) })
                }
            }
        }
    }
}

@Composable
private fun DuplicateRow(file: DriveFile, onOpen: () -> Unit, trailing: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FileThumbnail(
            file = file,
            contentDescription = null,
            modifier = Modifier.size(ICON_TILE).clip(MaterialTheme.shapes.medium)
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = file.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${Formatters.bytes(file.sizeBytes)} · ${Formatters.date(file.addedAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}
