package com.drdisagree.teledrive.presentation.automation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.FileRule
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.presentation.files.FolderPickerHost
import com.drdisagree.teledrive.presentation.tools.TagChip
import com.drdisagree.teledrive.presentation.tools.ToolDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_save
import com.drdisagree.teledrive.resources.rules_edit
import com.drdisagree.teledrive.resources.rules_existing
import com.drdisagree.teledrive.resources.rules_favorite
import com.drdisagree.teledrive.resources.rules_folder
import com.drdisagree.teledrive.resources.rules_folder_none
import com.drdisagree.teledrive.resources.rules_folder_pick
import com.drdisagree.teledrive.resources.rules_matches
import com.drdisagree.teledrive.resources.rules_new
import com.drdisagree.teledrive.resources.rules_read_as
import com.drdisagree.teledrive.resources.rules_tags
import com.drdisagree.teledrive.resources.rules_tags_new
import com.drdisagree.teledrive.resources.rules_when
import com.drdisagree.teledrive.resources.rules_when_hint
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RuleDialog(rule: FileRule, viewModel: AutomationViewModel, onDismiss: () -> Unit) {
    val known by viewModel.allTags.collectAsStateWithLifecycle()
    var condition by remember { mutableStateOf(rule.condition) }
    var folderId by remember { mutableStateOf(rule.targetFolderId) }
    var tags by remember { mutableStateOf(rule.tags) }
    var newTag by remember { mutableStateOf("") }
    var favorite by remember { mutableStateOf(rule.favorite) }
    var existing by remember { mutableStateOf(false) }
    var pickingFolder by remember { mutableStateOf(false) }
    val understood = remember(condition) { if (condition.isBlank()) emptyList() else viewModel.readAs(condition) }
    val matching by produceState<Int?>(null, condition) {
        value = null
        delay(300.milliseconds)
        value = if (condition.isBlank()) null else viewModel.matching(condition)
    }
    val path by produceState("", folderId) { value = folderId?.let { viewModel.pathOf(it) }.orEmpty() }
    val allTags = tags + listOfNotNull(newTag.trim().trimStart('#').takeIf { it.isNotEmpty() && it !in tags })
    val result = rule.copy(condition = condition.trim(), targetFolderId = folderId, tags = allTags, favorite = favorite)

    if (pickingFolder) {
        FolderPickerHost(
            title = stringResource(Res.string.rules_folder),
            confirmLabel = stringResource(Res.string.rules_folder_pick),
            loadChildren = viewModel::childFolders,
            createFolder = viewModel::createFolderIn,
            onConfirm = {
                folderId = it
                pickingFolder = false
            },
            onDismiss = { pickingFolder = false }
        )
        return
    }

    ToolDialog(
        title = stringResource(if (rule.id.isEmpty()) Res.string.rules_new else Res.string.rules_edit),
        confirmLabel = stringResource(Res.string.common_save),
        canConfirm = condition.isNotBlank() && result.doesSomething,
        onConfirm = {
            viewModel.save(result, existing)
            onDismiss()
        },
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = condition,
            onValueChange = { condition = it },
            singleLine = true,
            label = { Text(stringResource(Res.string.rules_when)) },
            placeholder = { Text(stringResource(Res.string.rules_when_hint)) },
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
        if (understood.isNotEmpty()) {
            Text(
                stringResource(Res.string.rules_read_as, understood.joinToString(" · ")),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        matching?.let {
            Text(
                stringResource(Res.string.rules_matches, it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { pickingFolder = true }, modifier = Modifier.weight(1f, fill = false)) {
                Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(path.ifEmpty { stringResource(Res.string.rules_folder) }, maxLines = 1, overflow = TextOverflow.StartEllipsis)
            }
            if (folderId != null) {
                IconButton(onClick = { folderId = null }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.rules_folder_none))
                }
            }
        }
        Text(stringResource(Res.string.rules_tags), style = MaterialTheme.typography.titleSmall)
        val offered = (tags + known.map { it.name }).distinctBy { it.lowercase() }
        if (offered.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                offered.forEach { tag ->
                    TagChip(name = tag, selected = tag in tags, onClick = { tags = if (tag in tags) tags - tag else tags + tag })
                }
            }
        }
        OutlinedTextField(
            value = newTag,
            onValueChange = { newTag = it.take(MAX_TAG) },
            singleLine = true,
            label = { Text(stringResource(Res.string.rules_tags_new)) },
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
        CheckRow(stringResource(Res.string.rules_favorite), favorite) { favorite = it }
        CheckRow(stringResource(Res.string.rules_existing), existing) { existing = it }
    }
}

@Composable
internal fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.width(12.dp))
        Text(text)
    }
}

private const val MAX_TAG = 24
