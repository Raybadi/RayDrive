package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.BatchRename
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_rename
import com.drdisagree.teledrive.resources.rename_many_default
import com.drdisagree.teledrive.resources.rename_many_find
import com.drdisagree.teledrive.resources.rename_many_none
import com.drdisagree.teledrive.resources.rename_many_pattern
import com.drdisagree.teledrive.resources.rename_many_pattern_hint
import com.drdisagree.teledrive.resources.rename_many_pattern_label
import com.drdisagree.teledrive.resources.rename_many_replace
import com.drdisagree.teledrive.resources.rename_many_same
import com.drdisagree.teledrive.resources.rename_many_start
import com.drdisagree.teledrive.resources.rename_many_title
import com.drdisagree.teledrive.resources.rename_many_with
import java.time.Instant
import java.time.ZoneId
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun RenameManyDialog(fileIds: List<String>, viewModel: FileToolsViewModel, onDismiss: () -> Unit) {
    var files by remember { mutableStateOf<List<DriveFile>>(emptyList()) }
    LaunchedEffect(fileIds) { files = viewModel.filesOf(fileIds) }
    var replacing by remember { mutableStateOf(false) }
    val usual = stringResource(Res.string.rename_many_default)
    var pattern by remember { mutableStateOf(usual) }
    var start by remember { mutableStateOf("1") }
    var find by remember { mutableStateOf("") }
    var with by remember { mutableStateOf("") }

    val rename = if (replacing) {
        BatchRename(find = find, replaceWith = with)
    } else {
        BatchRename(pattern = pattern, start = start.toIntOrNull() ?: 1)
    }
    val names = remember(files, rename) {
        if (replacing && find.isEmpty()) emptyMap() else rename.plan(files) { dayOf(it.createdAt) }
    }
    val clash = files.size > 1 && !replacing && !rename.tellsApart

    ToolDialog(
        title = stringResource(Res.string.rename_many_title, fileIds.size),
        confirmLabel = stringResource(Res.string.common_rename),
        canConfirm = names.isNotEmpty() && !clash,
        onConfirm = {
            viewModel.rename(names)
            onDismiss()
        },
        onDismiss = onDismiss
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !replacing,
                onClick = { replacing = false },
                label = { Text(stringResource(Res.string.rename_many_pattern)) }
            )
            FilterChip(
                selected = replacing,
                onClick = { replacing = true },
                label = { Text(stringResource(Res.string.rename_many_replace)) }
            )
        }
        if (replacing) {
            Field(find, Res.string.rename_many_find) { find = it }
            Field(with, Res.string.rename_many_with) { with = it }
        } else {
            Field(pattern, Res.string.rename_many_pattern_label) { pattern = it }
            Text(
                stringResource(Res.string.rename_many_pattern_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Field(start, Res.string.rename_many_start) { typed -> start = typed.filter(Char::isDigit).take(6) }
        }
        when {
            clash -> Text(stringResource(Res.string.rename_many_same), color = MaterialTheme.colorScheme.error)

            names.isEmpty() && files.isNotEmpty() -> Text(
                stringResource(Res.string.rename_many_none),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            else -> files.filter { it.id in names }.take(PREVIEW_ROWS).forEach { file ->
                Column {
                    Text(
                        file.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis
                    )
                    Text(names.getValue(file.id), maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                }
            }
        }
    }
}

@Composable
private fun Field(value: String, label: StringResource, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        label = { Text(stringResource(label)) },
        modifier = Modifier.fillMaxWidth().dpadExit()
    )
}

private fun dayOf(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toString()

private const val PREVIEW_ROWS = 3
