package com.drdisagree.teledrive.presentation.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.presentation.cleanup.PhotoTile
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.presentation.components.LoadingState
import com.drdisagree.teledrive.presentation.components.MenuAction
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarItem
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.navigation.Route
import com.drdisagree.teledrive.presentation.playlist.BackButton
import com.drdisagree.teledrive.presentation.playlist.RowMenu
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import com.drdisagree.teledrive.presentation.tools.LocalFileTools
import com.drdisagree.teledrive.presentation.tools.ToolDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_name
import com.drdisagree.teledrive.resources.common_save
import com.drdisagree.teledrive.resources.people_hide
import com.drdisagree.teledrive.resources.people_join_hint
import com.drdisagree.teledrive.resources.people_name
import com.drdisagree.teledrive.resources.people_not_this
import com.drdisagree.teledrive.resources.people_unhide
import com.drdisagree.teledrive.resources.people_unnamed
import com.drdisagree.teledrive.resources.slideshow_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonScreen(onBack: () -> Unit, onOpenFile: (String, PreviewSequence) -> Unit, viewModel: PersonViewModel = koinViewModel()) {
    val (there, person) = viewModel.person.collectAsStateWithLifecycle().value
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val tools = LocalFileTools.current
    var naming by remember { mutableStateOf(false) }
    val unnamed = stringResource(Res.string.people_unnamed)
    LaunchedEffect(there) { if (!there) onBack() }

    if (naming) {
        var name by remember { mutableStateOf(person?.name.orEmpty()) }
        ToolDialog(
            title = stringResource(Res.string.people_name),
            confirmLabel = stringResource(Res.string.common_save),
            onConfirm = {
                naming = false
                viewModel.rename(name)
            },
            onDismiss = { naming = false }
        ) {
            OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(Res.string.common_name)) }, modifier = Modifier.fillMaxWidth())
            Text(
                stringResource(Res.string.people_join_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    GlassScaffold(
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(false),
                title = { GlassToolbarTitle { Text(person?.name?.ifEmpty { null } ?: unnamed, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (person != null) GlassToolbarItem {
                        IconTooltip(label = stringResource(Res.string.people_name)) {
                            IconButton(onClick = { naming = true }) { Icon(Icons.Filled.Edit, contentDescription = stringResource(Res.string.people_name)) }
                        }
                        RowMenu(
                            listOf(
                                MenuAction(stringResource(Res.string.slideshow_title), Icons.Filled.Slideshow) {
                                    tools.go(Route.Slideshow(photos.orEmpty().take(MAX_SLIDES).map { it.id }))
                                },
                                MenuAction(
                                    stringResource(if (person.isHidden) Res.string.people_unhide else Res.string.people_hide),
                                    if (person.isHidden) Icons.Filled.Visibility else Icons.Filled.VisibilityOff
                                ) { viewModel.setHidden(!person.isHidden) }
                            )
                        )
                    }
                }
            )
        }
    ) { padding ->
        val list = photos ?: return@GlassScaffold LoadingState(Modifier.padding(padding))
        Column(Modifier.fillMaxSize().padding(padding)) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(112.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(list, key = { it.id }) { photo ->
                    PhotoTile(
                        photo = photo,
                        selected = photo.id in selection,
                        badge = null,
                        onToggle = { viewModel.toggle(photo.id) },
                        onOpen = { onOpenFile(photo.id, viewModel.sequence()) },
                        modifier = Modifier.animateItem().aspectRatio(1f)
                    )
                }
            }
            if (selection.isNotEmpty()) {
                Button(onClick = { viewModel.takeOut() }, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(stringResource(Res.string.people_not_this, selection.size))
                }
            }
        }
    }
}

private const val MAX_SLIDES = 500
