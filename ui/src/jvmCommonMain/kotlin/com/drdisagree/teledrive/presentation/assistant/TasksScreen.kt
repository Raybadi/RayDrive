package com.drdisagree.teledrive.presentation.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.ai.AssistantTasks
import com.drdisagree.teledrive.domain.model.AssistantTask
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.presentation.components.LoadingState
import com.drdisagree.teledrive.presentation.components.MenuAction
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarItem
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.components.rememberToolbarLift
import com.drdisagree.teledrive.presentation.playlist.BackButton
import com.drdisagree.teledrive.presentation.playlist.RowMenu
import com.drdisagree.teledrive.presentation.tools.ToolDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_setup_needed_text
import com.drdisagree.teledrive.resources.autotasks_about
import com.drdisagree.teledrive.resources.autotasks_add
import com.drdisagree.teledrive.resources.autotasks_edit
import com.drdisagree.teledrive.resources.autotasks_idea_bills
import com.drdisagree.teledrive.resources.autotasks_idea_bills_text
import com.drdisagree.teledrive.resources.autotasks_idea_check
import com.drdisagree.teledrive.resources.autotasks_idea_check_text
import com.drdisagree.teledrive.resources.autotasks_idea_receipts
import com.drdisagree.teledrive.resources.autotasks_idea_receipts_text
import com.drdisagree.teledrive.resources.autotasks_idea_tidy
import com.drdisagree.teledrive.resources.autotasks_idea_tidy_text
import com.drdisagree.teledrive.resources.autotasks_idea_week
import com.drdisagree.teledrive.resources.autotasks_idea_week_text
import com.drdisagree.teledrive.resources.autotasks_ideas
import com.drdisagree.teledrive.resources.autotasks_name
import com.drdisagree.teledrive.resources.autotasks_next
import com.drdisagree.teledrive.resources.autotasks_paused
import com.drdisagree.teledrive.resources.autotasks_permission_note
import com.drdisagree.teledrive.resources.autotasks_results
import com.drdisagree.teledrive.resources.autotasks_run_now
import com.drdisagree.teledrive.resources.autotasks_running
import com.drdisagree.teledrive.resources.autotasks_title
import com.drdisagree.teledrive.resources.autotasks_what
import com.drdisagree.teledrive.resources.autotasks_what_hint
import com.drdisagree.teledrive.resources.common_delete
import com.drdisagree.teledrive.resources.common_save
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** What Raybot does by itself, with the days and times. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(onBack: () -> Unit, onOpenChat: (String) -> Unit, viewModel: TasksViewModel = koinViewModel()) {
    val tasks by viewModel.all.collectAsStateWithLifecycle()
    val running by viewModel.running.collectAsStateWithLifecycle()
    val ready by viewModel.ready.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val lifted by rememberToolbarLift(listState)
    var editing by remember { mutableStateOf<Draft?>(null) }
    var settingUp by rememberSaveable { mutableStateOf(false) }
    if (settingUp) AiSetupDialog(onDismiss = { settingUp = false })
    editing?.let { draft ->
        TaskDialog(
            draft,
            onSave = {
                viewModel.save(it.id, it.title, it.prompt, it.minuteOfDay, it.days, it.enabled)
                editing = null
            },
            onDismiss = { editing = null }
        )
    }
    GlassScaffold(
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(lifted),
                title = { GlassToolbarTitle { Text(stringResource(Res.string.autotasks_title)) } },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    GlassToolbarItem {
                        IconTooltip(label = stringResource(Res.string.autotasks_add)) {
                            IconButton(onClick = { if (ready) editing = Draft() else settingUp = true }) {
                                Icon(Icons.Filled.Add, contentDescription = stringResource(Res.string.autotasks_add))
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        val list = tasks ?: return@GlassScaffold LoadingState(Modifier.padding(padding))
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding.add(horizontal = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "about") {
                Text(
                    stringResource(if (ready) Res.string.autotasks_about else Res.string.ai_setup_needed_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                )
            }
            items(list, key = { it.id }) { task ->
                TaskRow(
                    task, task.id == running,
                    onClick = { editing = Draft(task.id, task.title, task.prompt, task.minuteOfDay, task.days, task.enabled) },
                    onEnabled = { viewModel.setEnabled(task.id, it) },
                    actions = listOfNotNull(
                        MenuAction(stringResource(Res.string.autotasks_run_now), Icons.Filled.PlayArrow) { viewModel.runNow(task.id) }
                            .takeIf { ready && running == null },
                        task.chatId?.let { chat -> MenuAction(stringResource(Res.string.autotasks_results), Icons.AutoMirrored.Filled.Chat) { onOpenChat(chat) } },
                        MenuAction(stringResource(Res.string.common_delete), Icons.Filled.DeleteOutline) { viewModel.remove(task.id) }
                    ),
                    modifier = Modifier.animateItem()
                )
            }
            item(key = "ideas") {
                Text(
                    stringResource(Res.string.autotasks_ideas),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp, top = 16.dp)
                )
            }
            items(IDEAS, key = { it.title.key }) { idea ->
                val title = stringResource(idea.title)
                val prompt = stringResource(idea.prompt)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.extraLarge)
                        .clickable(role = Role.Button) {
                            if (ready) editing = Draft(null, title, prompt, idea.minuteOfDay, idea.days) else settingUp = true
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(title, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            taskTimeLabel(idea.days, idea.minuteOfDay),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private data class Draft(
    val id: String? = null,
    val title: String = "",
    val prompt: String = "",
    val minuteOfDay: Int = 8 * 60,
    val days: Set<Int> = AssistantTask.EVERY_DAY,
    val enabled: Boolean = true
)

private class Idea(val title: StringResource, val prompt: StringResource, val days: Set<Int>, val minuteOfDay: Int)

private val IDEAS = listOf(
    Idea(Res.string.autotasks_idea_week, Res.string.autotasks_idea_week_text, setOf(7), 19 * 60),
    Idea(Res.string.autotasks_idea_tidy, Res.string.autotasks_idea_tidy_text, setOf(5), 20 * 60),
    Idea(Res.string.autotasks_idea_bills, Res.string.autotasks_idea_bills_text, setOf(1), 7 * 60),
    Idea(Res.string.autotasks_idea_receipts, Res.string.autotasks_idea_receipts_text, setOf(6), 9 * 60),
    Idea(Res.string.autotasks_idea_check, Res.string.autotasks_idea_check_text, setOf(3), 21 * 60)
)

@Composable
private fun TaskRow(
    task: AssistantTask,
    running: Boolean,
    onClick: () -> Unit,
    onEnabled: (Boolean) -> Unit,
    actions: List<MenuAction>,
    modifier: Modifier
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (running) Raybot(Modifier.size(28.dp), RaybotMood.THINKING)
        else Icon(Icons.Filled.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(task.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(taskTimeLabel(task.days, task.minuteOfDay), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                when {
                    running -> stringResource(Res.string.autotasks_running)
                    task.enabled -> stringResource(Res.string.autotasks_next, Formatters.dateTime(task.nextRunAt))
                    else -> stringResource(Res.string.autotasks_paused)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = task.enabled, onCheckedChange = onEnabled)
        RowMenu(actions)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TaskDialog(draft: Draft, onSave: (Draft) -> Unit, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf(draft.title) }
    var prompt by remember { mutableStateOf(draft.prompt) }
    var days by remember { mutableStateOf(draft.days) }
    val time = rememberTimePickerState(draft.minuteOfDay / 60, draft.minuteOfDay % 60, is24Hour = true)
    ToolDialog(
        title = stringResource(if (draft.id == null) Res.string.autotasks_add else Res.string.autotasks_edit),
        confirmLabel = stringResource(Res.string.common_save),
        canConfirm = prompt.isNotBlank() && days.isNotEmpty(),
        onConfirm = { onSave(draft.copy(title = title, prompt = prompt, minuteOfDay = time.hour * 60 + time.minute, days = days)) },
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            prompt, { prompt = it.take(AssistantTasks.MAX_PROMPT) },
            label = { Text(stringResource(Res.string.autotasks_what)) },
            placeholder = { Text(stringResource(Res.string.autotasks_what_hint)) },
            minLines = 3, maxLines = 7,
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
        OutlinedTextField(
            title, { title = it }, label = { Text(stringResource(Res.string.autotasks_name)) }, singleLine = true,
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..7).forEach { day ->
                FilterChip(selected = day in days, onClick = { days = if (day in days) days - day else days + day }, label = { Text(dayLabel(day)) })
            }
        }
        TimeInput(time, Modifier.align(Alignment.CenterHorizontally))
        Text(
            stringResource(Res.string.autotasks_permission_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
