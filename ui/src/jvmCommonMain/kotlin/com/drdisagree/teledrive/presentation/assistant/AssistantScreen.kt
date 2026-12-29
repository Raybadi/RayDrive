package com.drdisagree.teledrive.presentation.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.ai.ChatItem
import com.drdisagree.teledrive.core.ai.StepStatus
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.presentation.components.VerticalScrollbar
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarItem
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.components.rememberToolbarLift
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_new_chat
import com.drdisagree.teledrive.resources.ai_thinking
import com.drdisagree.teledrive.resources.ai_title
import com.drdisagree.teledrive.resources.common_back
import com.drdisagree.teledrive.resources.settings_section_assistant_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantScreen(
    onBack: () -> Unit,
    onOpenFile: (String, PreviewSequence) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: AssistantViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ready by viewModel.ready.collectAsStateWithLifecycle()
    var draft by rememberSaveable { mutableStateOf(viewModel.prompt) }
    var settingUp by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val lifted by rememberToolbarLift(listState)

    if (settingUp) AiSetupDialog(onDismiss = { settingUp = false })

    fun send(text: String) {
        if (ready != true) {
            settingUp = true
            return
        }
        viewModel.send(text)
        draft = ""
    }

    val rows = state.items.size + if (state.busy) 1 else 0
    LaunchedEffect(rows, state.waiting?.id) {
        if (rows > 0) listState.animateScrollToItem(rows - 1)
    }

    GlassScaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(lifted),
                title = { GlassToolbarTitle { Text(stringResource(Res.string.ai_title)) } },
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
                    if (state.items.isNotEmpty()) {
                        GlassToolbarItem {
                            IconTooltip(label = stringResource(Res.string.ai_new_chat)) {
                                IconButton(onClick = viewModel::clear) {
                                    Icon(
                                        Icons.Filled.EditNote,
                                        contentDescription = stringResource(Res.string.ai_new_chat)
                                    )
                                }
                            }
                        }
                    }
                    GlassToolbarItem {
                        IconTooltip(label = stringResource(Res.string.settings_section_assistant_title)) {
                            IconButton(onClick = onOpenSettings) {
                                Icon(
                                    Icons.Filled.Tune,
                                    contentDescription = stringResource(Res.string.settings_section_assistant_title)
                                )
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            AssistantInput(
                text = draft,
                onTextChange = { draft = it },
                busy = state.busy,
                onSend = { send(draft) },
                onStop = viewModel::stop
            )
        }
    ) { padding ->
        if (state.items.isEmpty()) {
            AssistantWelcome(
                ready = ready,
                onSetUp = { settingUp = true },
                onAsk = ::send,
                contentPadding = padding
            )
            return@GlassScaffold
        }
        Box {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = padding.add(horizontal = 16.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(state.items, key = { it.id }) { item ->
                    Box(Modifier.animateItem().fillMaxWidth()) {
                        when (item) {
                            is ChatItem.Question -> QuestionBubble(item.text)
                            is ChatItem.Answer -> AnswerText(item.text)
                            is ChatItem.Files -> FoundFiles(item.fileIds, viewModel, onOpenFile)
                            is ChatItem.Problem -> ProblemCard(
                                item = item,
                                onRetry = viewModel::retry,
                                onSetUp = { settingUp = true }
                            )

                            is ChatItem.Step -> if (item.status == StepStatus.WAITING) {
                                ApprovalCard(item.action, onAnswer = viewModel::answer)
                            } else {
                                StepRow(item, onUndo = { viewModel.undo(item.id) })
                            }
                        }
                    }
                }
                if (state.busy && state.waiting == null) {
                    item(key = "thinking") { Thinking(Modifier.animateItem()) }
                }
            }
            VerticalScrollbar(
                listState,
                PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Thinking(modifier: Modifier = Modifier) {
    Row(modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        LoadingIndicator(Modifier.size(32.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(Res.string.ai_thinking), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
