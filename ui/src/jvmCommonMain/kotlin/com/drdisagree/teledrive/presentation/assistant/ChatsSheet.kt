package com.drdisagree.teledrive.presentation.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.core.ai.AssistantState
import com.drdisagree.teledrive.core.ai.ChatSummary
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.components.ActionMenu
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.components.FocusRingHost
import com.drdisagree.teledrive.presentation.components.MenuAction
import com.drdisagree.teledrive.presentation.components.RenameDialog
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.presentation.components.glass.GlassModalBottomSheet
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_chat_delete
import com.drdisagree.teledrive.resources.ai_chat_delete_text
import com.drdisagree.teledrive.resources.ai_chat_messages
import com.drdisagree.teledrive.resources.ai_chat_pin
import com.drdisagree.teledrive.resources.ai_chat_unpin
import com.drdisagree.teledrive.resources.ai_chats
import com.drdisagree.teledrive.resources.ai_chats_none
import com.drdisagree.teledrive.resources.ai_chats_note
import com.drdisagree.teledrive.resources.ai_chats_search
import com.drdisagree.teledrive.resources.autotasks_waiting
import com.drdisagree.teledrive.resources.common_delete
import com.drdisagree.teledrive.resources.common_more_options
import com.drdisagree.teledrive.resources.common_rename
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Every kept conversation, newest first below the pinned ones. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatsSheet(state: AssistantState, viewModel: AssistantViewModel, onDismiss: () -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var renaming by remember { mutableStateOf<ChatSummary?>(null) }
    var deleting by remember { mutableStateOf<ChatSummary?>(null) }
    val shown = state.chats.filter { it.title.contains(search.trim(), ignoreCase = true) }

    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        FocusRingHost {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text(
                    stringResource(Res.string.ai_chats),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                Spacer(Modifier.height(12.dp))
                if (state.chats.size > SEARCH_FROM) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        placeholder = { Text(stringResource(Res.string.ai_chats_search)) },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().dpadExit()
                    )
                    Spacer(Modifier.height(8.dp))
                }
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    if (shown.isEmpty()) {
                        item {
                            Text(
                                stringResource(Res.string.ai_chats_none),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 24.dp)
                            )
                        }
                    }
                    items(shown, key = { it.id }) { chat ->
                        ChatRow(
                            chat = chat,
                            open = chat.id == state.chatId,
                            busy = chat.id == state.busyChat,
                            onOpen = {
                                viewModel.openChat(chat.id)
                                onDismiss()
                            },
                            onPin = { viewModel.pinChat(chat.id, !chat.pinned) },
                            onRename = { renaming = chat },
                            onDelete = { deleting = chat },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
                Text(
                    stringResource(Res.string.ai_chats_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp)
                )
            }
        }
    }
    renaming?.let { chat ->
        RenameDialog(
            title = stringResource(Res.string.common_rename),
            initialValue = chat.title,
            confirmLabel = stringResource(Res.string.common_rename),
            onConfirm = {
                viewModel.renameChat(chat.id, it)
                renaming = null
            },
            onDismiss = { renaming = null }
        )
    }
    deleting?.let { chat ->
        ConfirmDialog(
            title = stringResource(Res.string.ai_chat_delete),
            message = stringResource(Res.string.ai_chat_delete_text),
            confirmLabel = stringResource(Res.string.common_delete),
            destructive = true,
            onConfirm = {
                viewModel.deleteChat(chat.id)
                deleting = null
            },
            onDismiss = { deleting = null }
        )
    }
}

@Composable
private fun ChatRow(
    chat: ChatSummary,
    open: Boolean,
    busy: Boolean,
    onOpen: () -> Unit,
    onPin: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(if (open) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onOpen)
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (busy) {
            Raybot(Modifier.size(24.dp), RaybotMood.THINKING)
        } else {
            Icon(
                if (chat.pinned) Icons.Filled.PushPin else Icons.AutoMirrored.Filled.Chat,
                contentDescription = null,
                tint = if (chat.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(chat.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                Formatters.dateTime(chat.updatedAt) + " · " + stringResource(Res.string.ai_chat_messages, chat.messages),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (chat.held > 0) Text(
                pluralStringResource(Res.plurals.autotasks_waiting, chat.held, chat.held),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.common_more_options))
            }
            ActionMenu(
                expanded = menu,
                onDismissRequest = { menu = false },
                actions = listOf(
                    MenuAction(
                        stringResource(if (chat.pinned) Res.string.ai_chat_unpin else Res.string.ai_chat_pin),
                        Icons.Filled.PushPin
                    ) {
                        menu = false
                        onPin()
                    },
                    MenuAction(stringResource(Res.string.common_rename), Icons.Filled.Edit) {
                        menu = false
                        onRename()
                    },
                    MenuAction(stringResource(Res.string.common_delete), Icons.Filled.DeleteOutline) {
                        menu = false
                        onDelete()
                    }
                )
            )
        }
    }
}

private const val SEARCH_FROM = 6
