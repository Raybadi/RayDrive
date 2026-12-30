package com.drdisagree.teledrive.presentation.note.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.core.files.Checklist
import com.drdisagree.teledrive.core.files.Markdown
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.tasks_add
import com.drdisagree.teledrive.resources.tasks_clear_done
import com.drdisagree.teledrive.resources.tasks_new
import com.drdisagree.teledrive.resources.tasks_progress
import com.drdisagree.teledrive.resources.tasks_remove
import org.jetbrains.compose.resources.stringResource

/** Ticks, rewords, adds and removes the tasks of a note. Its other lines are shown but not changed here. */
@Composable
internal fun ChecklistEditor(body: String, enabled: Boolean, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val lines = remember(body) { Checklist.read(body) }
    val tasks = lines.count { it.isTask }
    val done = lines.count { it.isTask && it.done }
    var fresh by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    fun change(index: Int, line: Checklist.Line?) =
        onChange(Checklist.write(lines.mapIndexedNotNull { i, old -> if (i == index) line else old }))

    fun add() {
        if (fresh.isBlank()) return
        onChange(Checklist.add(body, listOf(fresh)))
        fresh = ""
        focus.requestFocus()
    }

    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 96.dp)) {
        if (tasks > 0) item(key = "progress") {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(Res.string.tasks_progress, done, tasks),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    if (done > 0) TextButton(onClick = { onChange(Checklist.withoutDone(body)) }, enabled = enabled) {
                        Text(stringResource(Res.string.tasks_clear_done))
                    }
                }
                LinearProgressIndicator(progress = { done / tasks.toFloat() }, modifier = Modifier.fillMaxWidth())
            }
        }
        itemsIndexed(lines) { index, line ->
            when {
                line.isTask -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = (line.indent.length * 8).dp)) {
                    Checkbox(checked = line.done, enabled = enabled, onCheckedChange = { change(index, line.copy(done = it)) })
                    BasicTextField(
                        value = line.text,
                        onValueChange = { change(index, line.copy(text = it.replace('\n', ' '))) },
                        enabled = enabled,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (line.done) 0.5f else 1f),
                            textDecoration = if (line.done) TextDecoration.LineThrough else null
                        ),
                        modifier = Modifier.weight(1f).padding(vertical = 8.dp)
                    )
                    IconButton(onClick = { change(index, null) }, enabled = enabled) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(Res.string.tasks_remove, line.text),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                line.text.isNotBlank() -> Text(
                    Markdown.plain(line.text),
                    style = if (line.text.startsWith("#")) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
        item(key = "new") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                OutlinedTextField(
                    value = fresh,
                    onValueChange = { fresh = it },
                    enabled = enabled,
                    singleLine = true,
                    placeholder = { Text(stringResource(Res.string.tasks_new)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    modifier = Modifier.weight(1f).focusRequester(focus)
                )
                IconButton(onClick = ::add, enabled = enabled && fresh.isNotBlank()) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(Res.string.tasks_add))
                }
            }
        }
    }
}
