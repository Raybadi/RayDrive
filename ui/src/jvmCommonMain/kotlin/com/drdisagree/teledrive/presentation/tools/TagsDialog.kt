package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.FileTag
import com.drdisagree.teledrive.domain.model.TagColor
import com.drdisagree.teledrive.domain.model.Tags
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_delete
import com.drdisagree.teledrive.resources.common_save
import com.drdisagree.teledrive.resources.tags_add
import com.drdisagree.teledrive.resources.tags_apply
import com.drdisagree.teledrive.resources.tags_delete
import com.drdisagree.teledrive.resources.tags_delete_text
import com.drdisagree.teledrive.resources.tags_edit
import com.drdisagree.teledrive.resources.tags_empty
import com.drdisagree.teledrive.resources.tags_limit
import com.drdisagree.teledrive.resources.tags_name
import com.drdisagree.teledrive.resources.tags_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagsDialog(fileIds: List<String>, viewModel: FileToolsViewModel, onDismiss: () -> Unit) {
    val known by viewModel.allTags.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var before by remember { mutableStateOf<Set<String>?>(null) }
    var chosen by remember { mutableStateOf<Set<String>>(emptySet()) }
    var editing by remember { mutableStateOf<FileTag?>(null) }
    var creating by remember { mutableStateOf(false) }

    LaunchedEffect(fileIds) {
        // Only tags every file already has start out ticked.
        val common = viewModel.filesOf(fileIds).map { it.tags.toSet() }
            .reduceOrNull { shared, next -> shared intersect next }.orEmpty()
        before = common
        chosen = common
    }

    editing?.let { tag ->
        TagEditDialog(
            tag = tag,
            onSave = { name, color ->
                viewModel.updateTag(tag.name, name, color)
                if (tag.name in chosen && name != tag.name) {
                    chosen = chosen - tag.name + name
                    before = before?.let { if (tag.name in it) it - tag.name + name else it }
                }
                editing = null
            },
            suggested = null,
            onDelete = {
                viewModel.deleteTag(tag.name)
                chosen = chosen - tag.name
                before = before?.minus(tag.name)
                editing = null
            },
            onDismiss = { editing = null }
        )
        return
    }
    if (creating) {
        TagEditDialog(
            tag = null,
            suggested = TagColor.entries.firstOrNull { color -> known.none { it.color == color } },
            onSave = { name, color ->
                creating = false
                scope.launch {
                    viewModel.createTag(name, color)?.let { made ->
                        if (chosen.size < Tags.MAX_PER_FILE) chosen = chosen + made.name
                    }
                }
            },
            onDelete = null,
            onDismiss = { creating = false }
        )
        return
    }

    ToolDialog(
        title = stringResource(Res.string.tags_title),
        confirmLabel = stringResource(Res.string.tags_apply),
        canConfirm = before != null && chosen != before,
        onConfirm = {
            val old = before.orEmpty()
            viewModel.changeTags(fileIds, add = (chosen - old).toList(), remove = (old - chosen).toList())
            onDismiss()
        },
        onDismiss = onDismiss
    ) {
        if (known.isEmpty()) {
            Text(stringResource(Res.string.tags_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column {
            known.forEach { tag ->
                val selected = chosen.any { it.equals(tag.name, ignoreCase = true) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { TagChip(
                        name = tag.name,
                        selected = selected,
                        onClick = {
                            chosen = when {
                                selected -> chosen.filterNot { it.equals(tag.name, ignoreCase = true) }.toSet()
                                chosen.size < Tags.MAX_PER_FILE -> chosen + tag.name
                                else -> chosen
                            }
                        }
                    ) }
                    IconButton(onClick = { editing = tag }) {
                        Icon(Icons.Filled.Edit, contentDescription = stringResource(Res.string.tags_edit))
                    }
                }
            }
        }
        TextButton(onClick = { creating = true }) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.tags_add))
        }
        if (chosen.size >= Tags.MAX_PER_FILE) {
            Text(
                stringResource(Res.string.tags_limit, Tags.MAX_PER_FILE),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagEditDialog(
    tag: FileTag?,
    suggested: TagColor?,
    onSave: (String, TagColor) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(tag?.name.orEmpty()) }
    var picked by remember { mutableStateOf(tag?.color) }
    var confirmDelete by remember { mutableStateOf(false) }
    val clean = Tags.clean(name)
    val color = picked ?: suggested ?: TagColor.forName(clean.orEmpty())

    if (confirmDelete && onDelete != null) {
        ConfirmDialog(
            title = stringResource(Res.string.tags_delete),
            message = stringResource(Res.string.tags_delete_text),
            confirmLabel = stringResource(Res.string.common_delete),
            destructive = true,
            onConfirm = onDelete,
            onDismiss = { confirmDelete = false }
        )
        return
    }
    ToolDialog(
        title = stringResource(if (tag == null) Res.string.tags_add else Res.string.tags_edit),
        confirmLabel = stringResource(Res.string.common_save),
        canConfirm = clean != null,
        onConfirm = { clean?.let { onSave(it, color) } },
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(Tags.MAX_LENGTH) },
            singleLine = true,
            label = { Text(stringResource(Res.string.tags_name)) },
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TagColor.entries.forEach { choice ->
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .selectable(selected = choice == color, role = Role.RadioButton) { picked = choice }
                        .semantics { contentDescription = choice.name.lowercase() }
                        .padding(6.dp)
                        .background(choice.color, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (choice == color) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White)
                }
            }
        }
        if (onDelete != null) {
            TextButton(onClick = { confirmDelete = true }) {
                Text(stringResource(Res.string.tags_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
