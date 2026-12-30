package com.drdisagree.teledrive.presentation.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.ai.ChatItem
import com.drdisagree.teledrive.core.ai.StepStatus
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.ActionMenu
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.presentation.components.MenuAction
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarItem
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.platform.LocalImagePicker
import com.drdisagree.teledrive.presentation.platform.LocalVoiceInput
import com.drdisagree.teledrive.presentation.platform.PickResult
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import com.drdisagree.teledrive.presentation.tools.rememberTextCopier
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_chat_copy
import com.drdisagree.teledrive.resources.ai_chats
import com.drdisagree.teledrive.resources.ai_new_chat
import com.drdisagree.teledrive.resources.ai_title
import com.drdisagree.teledrive.resources.ai_you
import com.drdisagree.teledrive.resources.autotasks_held
import com.drdisagree.teledrive.resources.autotasks_title
import com.drdisagree.teledrive.resources.common_back
import com.drdisagree.teledrive.resources.common_more_options
import com.drdisagree.teledrive.resources.settings_section_assistant_title
import kotlinx.coroutines.flow.mapNotNull
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantScreen(
    onBack: () -> Unit,
    onOpenFile: (String, PreviewSequence) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTasks: () -> Unit,
    viewModel: AssistantViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val services by viewModel.services.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val photo by viewModel.photo.collectAsStateWithLifecycle()
    val file by viewModel.file.collectAsStateWithLifecycle()
    val hints by viewModel.hints.collectAsStateWithLifecycle()
    val favorites = preferences?.aiFavorites.orEmpty()
    val ready = services?.let { it.active != null }
    val imagePicker = LocalImagePicker.current
    val copy = rememberTextCopier()
    val opened = remember { System.currentTimeMillis() }
    var draft by rememberSaveable { mutableStateOf(viewModel.prompt) }
    var settingUp by rememberSaveable { mutableStateOf(false) }
    var choosingModel by rememberSaveable { mutableStateOf(false) }
    var showingChats by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    // Upwards is forwards here.
    val lifted by remember { derivedStateOf { listState.canScrollForward } }

    if (settingUp) AiSetupDialog(onDismiss = { settingUp = false })
    if (showingChats) ChatsSheet(state, viewModel, onDismiss = { showingChats = false })
    if (choosingModel) {
        ModelDialog(
            viewModel = viewModel,
            onAddService = {
                choosingModel = false
                settingUp = true
            },
            onDismiss = { choosingModel = false }
        )
    }

    fun send(text: String) {
        if (ready != true) {
            settingUp = true
            return
        }
        // One answer at a time, whichever chat it is for.
        if (state.busy) return
        viewModel.send(text)
        draft = ""
    }

    val voice = LocalVoiceInput.current
    LaunchedEffect(voice) { if (viewModel.takeTalk()) voice?.listen(::send) }

    // The list runs upwards, so the newest item keeps its place while it grows.
    LaunchedEffect(state.chatId, state.items.size, state.waiting?.id) { listState.animateScrollToItem(0) }

    GlassScaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(lifted),
                title = { GlassToolbarTitle {
                        Text(
                            state.chats.firstOrNull { it.id == state.chatId }?.title ?: stringResource(Res.string.ai_title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } },
                navigationIcon = {
                    GlassToolbarItem {
                        IconTooltip(label = stringResource(Res.string.common_back)) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(Res.string.common_back)
                                )
                            }
                        }
                    }
                },
                actions = {
                    GlassToolbarItem {
                        IconTooltip(label = stringResource(Res.string.ai_chats)) {
                            IconButton(onClick = { showingChats = true }) {
                                Icon(Icons.Filled.History, contentDescription = stringResource(Res.string.ai_chats))
                            }
                        }
                    }
                    if (state.items.isNotEmpty()) {
                        GlassToolbarItem {
                            IconTooltip(label = stringResource(Res.string.ai_new_chat)) {
                                IconButton(onClick = viewModel::newChat) {
                                    Icon(
                                        Icons.Filled.EditNote,
                                        contentDescription = stringResource(Res.string.ai_new_chat)
                                    )
                                }
                            }
                        }
                    }
                    GlassToolbarItem {
                        var menu by remember { mutableStateOf(false) }
                        val you = stringResource(Res.string.ai_you)
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.common_more_options))
                        }
                        ActionMenu(
                            expanded = menu,
                            onDismissRequest = { menu = false },
                            actions = listOfNotNull(
                                MenuAction(stringResource(Res.string.ai_chat_copy), Icons.Filled.ContentCopy) {
                                    menu = false
                                    copy(state.items.asText(you))
                                }.takeIf { state.items.isNotEmpty() },
                                MenuAction(stringResource(Res.string.autotasks_title), Icons.Filled.Schedule) {
                                    menu = false
                                    onOpenTasks()
                                },
                                MenuAction(stringResource(Res.string.settings_section_assistant_title), Icons.Filled.Tune) {
                                    menu = false
                                    onOpenSettings()
                                }
                            )
                        )
                    }
                }
            )
        },
        bottomBar = {
            AssistantInput(
                text = draft,
                onTextChange = { draft = it },
                busy = state.answeringHere,
                photo = photo,
                fileName = file?.second,
                model = services?.active?.model,
                onAttach = {
                    imagePicker.pick { result -> if (result is PickResult.Picked) viewModel.attach(result.path) }
                },
                onDropPhoto = viewModel::dropPhoto,
                onDropFile = viewModel::dropFile,
                onChangeModel = { choosingModel = true },
                onSend = { send(draft) },
                onStop = viewModel::stop
            )
        }
    ) { padding ->
        if (state.items.isEmpty()) {
            AssistantWelcome(
                ready = ready,
                favorites = favorites,
                onSetUp = { settingUp = true },
                onAsk = ::send,
                hints = hints,
                onOpenTasks = onOpenTasks,
                onOpenChat = viewModel::openChat,
                onRemoveFavorite = viewModel::toggleFavorite,
                contentPadding = padding
            )
            return@GlassScaffold
        }
        Box {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = padding.add(horizontal = 16.dp, top = 8.dp, bottom = 16.dp),
                reverseLayout = true,
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Top)
            ) {
                if (state.answeringHere && state.waiting == null) {
                    item(key = "thinking") { ThinkingRow(Modifier.animateItem()) }
                }
                items(state.items.asReversed(), key = { it.id }) { item ->
                    Box(Modifier.animateItem().fillMaxWidth()) {
                        when (item) {
                            is ChatItem.Question -> QuestionBubble(
                                item = item,
                                photo = item.photo?.let(viewModel::photoFile),
                                favorite = item.text.asFavorite() in favorites,
                                onFavorite = { viewModel.toggleFavorite(item.text.asFavorite()) }
                            )

                            is ChatItem.Answer -> AnswerText(item, fresh = item.at > opened)
                            is ChatItem.Files -> FoundFiles(item.fileIds, viewModel, onOpenFile)
                            is ChatItem.Problem -> ProblemCard(
                                item = item,
                                onRetry = viewModel::retry,
                                onSetUp = { settingUp = true },
                                onChangeModel = { if (ready == true) choosingModel = true else settingUp = true }
                            )

                            is ChatItem.Step -> when (item.status) {
                                StepStatus.WAITING -> ApprovalCard(item.action, onAnswer = viewModel::answer)
                                StepStatus.HELD -> ApprovalCard(item.action, stringResource(Res.string.autotasks_held)) { yes ->
                                    viewModel.answerHeld(item.id, yes)
                                }

                                else -> StepRow(item, onUndo = { viewModel.undo(item.id) })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Kept on one line, the way they are stored. */
private fun String.asFavorite(): String = replace('\n', ' ')

private fun List<ChatItem>.asText(you: String): String = mapNotNull { item ->
    when (item) {
        is ChatItem.Question -> "$you: ${item.text}"
        is ChatItem.Answer -> "Raybot: ${item.text}"
        else -> null
    }
}.joinToString("\n\n")
