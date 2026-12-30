package com.drdisagree.teledrive.presentation.cleanup

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.PhotoGroup
import com.drdisagree.teledrive.presentation.common.CollectSnackbarMessages
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.presentation.components.FileThumbnail
import com.drdisagree.teledrive.presentation.components.LoadingState
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassSnackbarHost
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.playlist.BackButton
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.cleanup_best
import com.drdisagree.teledrive.resources.cleanup_blurred
import com.drdisagree.teledrive.resources.cleanup_blurred_hint
import com.drdisagree.teledrive.resources.cleanup_blurred_none
import com.drdisagree.teledrive.resources.cleanup_clean
import com.drdisagree.teledrive.resources.cleanup_group
import com.drdisagree.teledrive.resources.cleanup_looking
import com.drdisagree.teledrive.resources.cleanup_screenshots
import com.drdisagree.teledrive.resources.cleanup_screenshots_hint
import com.drdisagree.teledrive.resources.cleanup_screenshots_none
import com.drdisagree.teledrive.resources.cleanup_similar
import com.drdisagree.teledrive.resources.cleanup_similar_all
import com.drdisagree.teledrive.resources.cleanup_similar_none
import com.drdisagree.teledrive.resources.cleanup_title
import com.drdisagree.teledrive.resources.cleanup_trash_message
import com.drdisagree.teledrive.resources.cleanup_trash_title
import com.drdisagree.teledrive.resources.common_move_trash
import com.drdisagree.teledrive.resources.duplicates_trash_action
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PhotoCleanupScreen(
    onBack: () -> Unit,
    onOpenFile: (String, PreviewSequence) -> Unit,
    viewModel: PhotoCleanupViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var confirming by remember { mutableStateOf(false) }
    CollectSnackbarMessages(viewModel.messages, snackbar)

    GlassScaffold(
        snackbarHost = { GlassSnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(false),
                title = { GlassToolbarTitle { Text(stringResource(Res.string.cleanup_title)) } },
                navigationIcon = { BackButton(onBack) }
            )
        }
    ) { padding ->
        val found = state.found ?: return@GlassScaffold LoadingState(Modifier.padding(padding))
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryTabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                listOf(
                    Res.string.cleanup_similar to found.similar.size,
                    Res.string.cleanup_blurred to found.blurred.size,
                    Res.string.cleanup_screenshots to found.screenshots.size
                ).forEachIndexed { index, (title, count) ->
                    Tab(
                        selected = tab == index,
                        onClick = { tab = index },
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        text = { Text(stringResource(title) + if (count > 0) " ($count)" else "", maxLines = 1) }
                    )
                }
            }
            state.looking?.let { done ->
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        stringResource(Res.string.cleanup_looking, done),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> SimilarPhotos(found.similar, state, viewModel, onOpenFile)
                    1 -> PhotoPick(found.blurred, Res.string.cleanup_blurred_hint, Res.string.cleanup_blurred_none, state, viewModel, onOpenFile)
                    else -> PhotoPick(
                        found.screenshots, Res.string.cleanup_screenshots_hint, Res.string.cleanup_screenshots_none, state, viewModel, onOpenFile
                    )
                }
            }
            if (state.selection.isNotEmpty()) {
                Button(
                    onClick = { confirming = true },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                ) { Text(stringResource(Res.string.duplicates_trash_action, Formatters.bytes(state.selectedBytes))) }
            }
        }
    }
    if (confirming) {
        val count = state.selection.size
        ConfirmDialog(
            title = pluralStringResource(Res.plurals.cleanup_trash_title, count, count),
            message = stringResource(Res.string.cleanup_trash_message),
            confirmLabel = stringResource(Res.string.common_move_trash),
            destructive = true,
            onConfirm = {
                confirming = false
                viewModel.trashSelected()
            },
            onDismiss = { confirming = false }
        )
    }
}

@Composable
private fun SimilarPhotos(
    groups: List<PhotoGroup>,
    state: PhotoCleanupUiState,
    viewModel: PhotoCleanupViewModel,
    onOpenFile: (String, PreviewSequence) -> Unit
) {
    if (groups.isEmpty()) return NothingFound(Res.string.cleanup_similar_none, state)
    val spare = remember(groups) { groups.flatMap { group -> group.photos.drop(1).map { it.id } } }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "all") { SelectAll(Res.string.cleanup_similar_all, spare, state, viewModel) }
        items(groups, key = { it.photos.first().id }) { group ->
            Column(
                Modifier
                    .animateItem()
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.extraLarge)
                    .padding(vertical = 14.dp)
            ) {
                Text(
                    pluralStringResource(Res.plurals.cleanup_group, group.photos.size, group.photos.size) + " · " +
                            Formatters.date(group.photos.first().createdAt),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(10.dp))
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(group.photos, key = { _, photo -> photo.id }) { index, photo ->
                        PhotoTile(
                            photo = photo,
                            selected = photo.id in state.selection,
                            badge = if (index == 0) stringResource(Res.string.cleanup_best) else null,
                            onToggle = if (index == 0) null else ({ viewModel.toggle(photo.id) }),
                            onOpen = { onOpenFile(photo.id, viewModel.sequenceOf(group.photos)) },
                            modifier = Modifier.size(132.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoPick(
    photos: List<DriveFile>,
    hint: StringResource,
    none: StringResource,
    state: PhotoCleanupUiState,
    viewModel: PhotoCleanupViewModel,
    onOpenFile: (String, PreviewSequence) -> Unit
) {
    if (photos.isEmpty()) return NothingFound(none, state)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(112.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "all", span = { GridItemSpan(maxLineSpan) }) { SelectAll(hint, photos.map { it.id }, state, viewModel) }
        gridItems(photos, key = { it.id }) { photo ->
            PhotoTile(
                photo = photo,
                selected = photo.id in state.selection,
                badge = null,
                onToggle = { viewModel.toggle(photo.id) },
                onOpen = { onOpenFile(photo.id, viewModel.sequenceOf(photos)) },
                modifier = Modifier.animateItem().aspectRatio(1f)
            )
        }
    }
}

@Composable
private fun NothingFound(text: StringResource, state: PhotoCleanupUiState) {
    // While photos are still being looked at, "nothing" would be a guess.
    if (state.looking != null) return
    EmptyState(icon = Icons.Outlined.PhotoLibrary, title = stringResource(Res.string.cleanup_clean), description = stringResource(text))
}

@Composable
private fun SelectAll(text: StringResource, ids: List<String>, state: PhotoCleanupUiState, viewModel: PhotoCleanupViewModel) {
    val all = state.selection.containsAll(ids)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .toggleable(value = all, role = Role.Checkbox, onValueChange = { viewModel.toggleAll(ids) })
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            stringResource(text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        Checkbox(checked = all, onCheckedChange = null)
    }
}

@Composable
internal fun PhotoTile(
    photo: DriveFile,
    selected: Boolean,
    badge: String?,
    onToggle: (() -> Unit)?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = onOpen)) {
        FileThumbnail(file = photo, contentDescription = photo.name, modifier = Modifier.fillMaxSize())
        if (selected) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)))
        if (badge != null) {
            Text(
                badge,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        if (onToggle != null) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp)
                    .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onToggle() }),
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.size(28.dp).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.75f), MaterialTheme.shapes.small))
                Checkbox(checked = selected, onCheckedChange = null)
            }
        }
    }
}
