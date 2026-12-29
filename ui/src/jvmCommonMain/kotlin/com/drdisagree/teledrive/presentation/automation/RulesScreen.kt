package com.drdisagree.teledrive.presentation.automation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.FileRule
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.presentation.components.LoadingState
import com.drdisagree.teledrive.presentation.components.MenuAction
import com.drdisagree.teledrive.presentation.components.entrance
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarItem
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.components.rememberEntranceState
import com.drdisagree.teledrive.presentation.components.rememberToolbarLift
import com.drdisagree.teledrive.presentation.playlist.BackButton
import com.drdisagree.teledrive.presentation.playlist.RowMenu
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_mark_favorite
import com.drdisagree.teledrive.resources.common_delete
import com.drdisagree.teledrive.resources.rules_empty
import com.drdisagree.teledrive.resources.rules_new
import com.drdisagree.teledrive.resources.rules_note
import com.drdisagree.teledrive.resources.rules_run_now
import com.drdisagree.teledrive.resources.rules_title
import com.drdisagree.teledrive.resources.rules_to
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulesScreen(onBack: () -> Unit, viewModel: AutomationViewModel = koinViewModel()) {
    val rules by viewModel.allRules.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val lifted by rememberToolbarLift(listState)
    val entrance = rememberEntranceState(ready = rules != null)
    var editing by remember { mutableStateOf<FileRule?>(null) }
    val blank = FileRule("", "", null, emptyList(), favorite = false, enabled = true)

    editing?.let { RuleDialog(it, viewModel, onDismiss = { editing = null }) }

    GlassScaffold(
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(lifted),
                title = { GlassToolbarTitle { Text(stringResource(Res.string.rules_title)) } },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    GlassToolbarItem {
                        IconTooltip(label = stringResource(Res.string.rules_new)) {
                            IconButton(onClick = { editing = blank }) {
                                Icon(Icons.Filled.Add, contentDescription = stringResource(Res.string.rules_new))
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        val list = rules ?: return@GlassScaffold LoadingState(Modifier.padding(padding))
        if (list.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.AutoFixHigh,
                title = stringResource(Res.string.rules_title),
                description = stringResource(Res.string.rules_empty),
                actionLabel = stringResource(Res.string.rules_new),
                onAction = { editing = blank },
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
            itemsIndexed(list, key = { _, it -> it.id }) { index, rule ->
                RuleRow(
                    rule = rule,
                    viewModel = viewModel,
                    onEdit = { editing = rule },
                    modifier = Modifier.animateItem().entrance(entrance, index)
                )
            }
            item(key = "note") {
                Text(
                    stringResource(Res.string.rules_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun RuleRow(rule: FileRule, viewModel: AutomationViewModel, onEdit: () -> Unit, modifier: Modifier) {
    val path by produceState("", rule.targetFolderId) { value = rule.targetFolderId?.let { viewModel.pathOf(it) }.orEmpty() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(role = Role.Button, onClick = onEdit)
            .padding(start = 20.dp, top = 12.dp, end = 4.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).alpha(if (rule.enabled) 1f else 0.5f)) {
            Text(rule.condition, style = MaterialTheme.typography.titleMedium)
            if (path.isNotEmpty()) {
                Text(
                    stringResource(Res.string.rules_to, path),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val rest = rule.tags.map { "#$it" } +
                    listOfNotNull(stringResource(Res.string.ai_mark_favorite).takeIf { rule.favorite })
            if (rest.isNotEmpty()) {
                Text(
                    rest.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Switch(checked = rule.enabled, onCheckedChange = { viewModel.save(rule.copy(enabled = it), existingToo = false) })
        RowMenu(
            listOf(
                MenuAction(stringResource(Res.string.rules_run_now), Icons.Filled.PlayArrow) { viewModel.runNow(rule) },
                MenuAction(stringResource(Res.string.common_delete), Icons.Filled.DeleteOutline) { viewModel.deleteRule(rule.id) }
            )
        )
    }
}
