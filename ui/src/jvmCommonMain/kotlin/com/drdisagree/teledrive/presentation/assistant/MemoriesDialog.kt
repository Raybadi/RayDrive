package com.drdisagree.teledrive.presentation.assistant

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.drdisagree.teledrive.core.ai.AssistantMemories
import com.drdisagree.teledrive.domain.model.AssistantMemory
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.presentation.tools.ToolDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_close
import com.drdisagree.teledrive.resources.memory_about
import com.drdisagree.teledrive.resources.memory_add
import com.drdisagree.teledrive.resources.memory_forget
import com.drdisagree.teledrive.resources.memory_hint
import com.drdisagree.teledrive.resources.memory_new
import com.drdisagree.teledrive.resources.memory_title
import org.jetbrains.compose.resources.stringResource

/** Everything Raybot was asked to remember, to look through, add to and delete from. */
@Composable
internal fun MemoriesDialog(memories: List<AssistantMemory>, onAdd: (String) -> Unit, onForget: (Long) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    ToolDialog(
        title = stringResource(Res.string.memory_title),
        confirmLabel = stringResource(Res.string.memory_add),
        canConfirm = text.isNotBlank() && memories.size < AssistantMemories.MAX_COUNT,
        dismissLabel = stringResource(Res.string.common_close),
        onConfirm = {
            onAdd(text)
            text = ""
        },
        onDismiss = onDismiss
    ) {
        Text(stringResource(Res.string.memory_about), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        memories.forEach { memory ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(memory.text, Modifier.weight(1f))
                IconButton(onClick = { onForget(memory.id) }) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = stringResource(Res.string.memory_forget),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        OutlinedTextField(
            text, { text = it.take(AssistantMemories.MAX_LENGTH) },
            label = { Text(stringResource(Res.string.memory_new)) },
            placeholder = { Text(stringResource(Res.string.memory_hint)) },
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
    }
}
