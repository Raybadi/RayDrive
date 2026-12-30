package com.drdisagree.teledrive.presentation.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.SmartFolder
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.components.HorizontalScrollbar
import com.drdisagree.teledrive.presentation.components.MenuAction
import com.drdisagree.teledrive.presentation.components.horizontalBleed
import com.drdisagree.teledrive.presentation.components.horizontalFadingEdges
import com.drdisagree.teledrive.presentation.components.keyboardCollection
import com.drdisagree.teledrive.presentation.components.keyboardCollectionItem
import com.drdisagree.teledrive.presentation.components.rememberKeyboardCollection
import com.drdisagree.teledrive.presentation.playlist.RowMenu
import com.drdisagree.teledrive.presentation.theme.accentTint
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_delete
import com.drdisagree.teledrive.resources.smart_folder_delete
import com.drdisagree.teledrive.resources.smart_folder_delete_text
import com.drdisagree.teledrive.resources.smart_folder_files
import com.drdisagree.teledrive.resources.smart_folders
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SmartFolders(
    folders: List<Pair<SmartFolder, Int>>,
    onOpen: (SmartFolder) -> Unit,
    onDelete: (String) -> Unit
) {
    val listState = rememberLazyListState()
    val keyboard = rememberKeyboardCollection(listState, horizontal = true)
    var deleting by remember { mutableStateOf<SmartFolder?>(null) }
    Column(Modifier.horizontalBleed(16.dp)) {
        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier = Modifier
                .horizontalFadingEdges(listState, 24.dp)
                .keyboardCollection(keyboard, folders.size, label = stringResource(Res.string.smart_folders))
        ) {
            itemsIndexed(folders, key = { _, (folder, _) -> folder.id }) { index, (folder, count) ->
                val tint = accentTint(index + 1)
                Row(
                    modifier = Modifier
                        .keyboardCollectionItem(keyboard, index)
                        .animateItem()
                        .widthIn(max = 260.dp)
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.28f), tint.copy(alpha = 0.06f))))
                        .clickable(role = Role.Button) { onOpen(folder) }
                        .padding(start = 14.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.FolderSpecial, contentDescription = null, tint = tint)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f, fill = false)) {
                        Text(
                            folder.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            stringResource(Res.string.smart_folder_files, count),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    RowMenu(
                        listOf(
                            MenuAction(stringResource(Res.string.smart_folder_delete), Icons.Filled.DeleteOutline) {
                                deleting = folder
                            }
                        )
                    )
                }
            }
        }
        HorizontalScrollbar(listState, Modifier.padding(start = 16.dp, top = 6.dp, end = 16.dp))
    }
    deleting?.let { folder ->
        ConfirmDialog(
            title = stringResource(Res.string.smart_folder_delete),
            message = stringResource(Res.string.smart_folder_delete_text),
            confirmLabel = stringResource(Res.string.common_delete),
            destructive = true,
            onConfirm = {
                deleting = null
                onDelete(folder.id)
            },
            onDismiss = { deleting = null }
        )
    }
}
