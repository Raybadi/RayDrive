package com.drdisagree.teledrive.presentation.automation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.Reminder
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.presentation.components.LoadingState
import com.drdisagree.teledrive.presentation.components.MenuAction
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.components.rememberToolbarLift
import com.drdisagree.teledrive.presentation.playlist.BackButton
import com.drdisagree.teledrive.presentation.playlist.RowMenu
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_delete
import com.drdisagree.teledrive.resources.reminder_open_file
import com.drdisagree.teledrive.resources.reminders_empty
import com.drdisagree.teledrive.resources.reminders_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(
    onBack: () -> Unit,
    onOpenFile: (String, PreviewSequence) -> Unit,
    viewModel: AutomationViewModel = koinViewModel()
) {
    val reminders by viewModel.allReminders.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val lifted by rememberToolbarLift(listState)
    var editing by remember { mutableStateOf<Reminder?>(null) }
    editing?.let { ReminderDialog(it, viewModel, onDismiss = { editing = null }) }

    GlassScaffold(
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(lifted),
                title = { GlassToolbarTitle { Text(stringResource(Res.string.reminders_title)) } },
                navigationIcon = { BackButton(onBack) }
            )
        }
    ) { padding ->
        val list = reminders ?: return@GlassScaffold LoadingState(Modifier.padding(padding))
        if (list.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.NotificationsActive,
                title = stringResource(Res.string.reminders_title),
                description = stringResource(Res.string.reminders_empty),
                modifier = Modifier.padding(padding)
            )
            return@GlassScaffold
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding.add(horizontal = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(list, key = { it.id }) { reminder ->
                Box(
                    Modifier
                        .animateItem()
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    ReminderItem(
                        reminder = reminder,
                        onClick = { editing = reminder },
                        onDone = { viewModel.complete(reminder.id) },
                        menu = {
                            RowMenu(
                                listOf(
                                    MenuAction(stringResource(Res.string.reminder_open_file), Icons.AutoMirrored.Filled.OpenInNew) {
                                        onOpenFile(reminder.fileId, PreviewSequence())
                                    },
                                    MenuAction(stringResource(Res.string.common_delete), Icons.Filled.DeleteOutline) {
                                        viewModel.deleteReminder(reminder.id)
                                    }
                                )
                            )
                        }
                    )
                }
            }
        }
    }
}
