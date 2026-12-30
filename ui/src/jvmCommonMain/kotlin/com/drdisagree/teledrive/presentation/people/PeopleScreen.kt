package com.drdisagree.teledrive.presentation.people

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.faces.FaceModels
import com.drdisagree.teledrive.domain.model.Person
import com.drdisagree.teledrive.presentation.common.CollectSnackbarMessages
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.components.LoadingState
import com.drdisagree.teledrive.presentation.components.MenuAction
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassSnackbarHost
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarItem
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.playlist.BackButton
import com.drdisagree.teledrive.presentation.playlist.RowMenu
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.people_fetching
import com.drdisagree.teledrive.resources.people_hide_hidden
import com.drdisagree.teledrive.resources.people_hint
import com.drdisagree.teledrive.resources.people_intro
import com.drdisagree.teledrive.resources.people_none
import com.drdisagree.teledrive.resources.people_off
import com.drdisagree.teledrive.resources.people_off_message
import com.drdisagree.teledrive.resources.people_off_title
import com.drdisagree.teledrive.resources.people_on
import com.drdisagree.teledrive.resources.people_photos
import com.drdisagree.teledrive.resources.people_show_hidden
import com.drdisagree.teledrive.resources.people_title
import com.drdisagree.teledrive.resources.people_unnamed
import com.drdisagree.teledrive.resources.people_waiting
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleScreen(onBack: () -> Unit, onOpen: (Long) -> Unit, viewModel: PeopleViewModel = koinViewModel()) {
    val on by viewModel.on.collectAsStateWithLifecycle()
    val all by viewModel.all.collectAsStateWithLifecycle()
    val waiting by viewModel.waiting.collectAsStateWithLifecycle()
    val fetching by viewModel.fetching.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    var stopping by remember { mutableStateOf(false) }
    CollectSnackbarMessages(viewModel.messages, snackbar)

    if (stopping) {
        ConfirmDialog(
            title = stringResource(Res.string.people_off_title),
            message = stringResource(Res.string.people_off_message),
            confirmLabel = stringResource(Res.string.people_off),
            destructive = true,
            onConfirm = {
                stopping = false
                viewModel.turnOff()
            },
            onDismiss = { stopping = false }
        )
    }
    GlassScaffold(
        snackbarHost = { GlassSnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(false),
                title = { GlassToolbarTitle { Text(stringResource(Res.string.people_title)) } },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (on == true) GlassToolbarItem {
                        RowMenu(
                            listOf(
                                MenuAction(
                                    stringResource(if (showHidden) Res.string.people_hide_hidden else Res.string.people_show_hidden),
                                    if (showHidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility
                                ) { showHidden = !showHidden },
                                MenuAction(stringResource(Res.string.people_off), Icons.Filled.DeleteOutline) { stopping = true }
                            )
                        )
                    }
                }
            )
        }
    ) { padding ->
        val people = all
        when {
            on == null || people == null -> LoadingState(Modifier.padding(padding))
            on == false -> Column(
                Modifier.fillMaxSize().padding(padding).padding(24.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Outlined.Face, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp))
                Text(
                    stringResource(Res.string.people_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(top = 16.dp)
                )
                Text(
                    stringResource(Res.string.people_intro, Formatters.bytes(FaceModels.TOTAL_BYTES)),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(max = 480.dp).padding(vertical = 16.dp)
                )
                val part = fetching
                if (part == null) {
                    Button(onClick = viewModel::turnOn) { Text(stringResource(Res.string.people_on)) }
                } else {
                    Text(stringResource(Res.string.people_fetching), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(progress = { part }, modifier = Modifier.padding(top = 12.dp).widthIn(max = 320.dp).fillMaxWidth())
                }
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(104.dp),
                contentPadding = padding.add(horizontal = 16.dp, top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "state", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        when {
                            waiting > 0 -> stringResource(Res.string.people_waiting, waiting)
                            people.isEmpty() -> stringResource(Res.string.people_none)
                            else -> stringResource(Res.string.people_hint)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(people.filter { showHidden || !it.isHidden }, key = { it.id }) { person ->
                    PersonTile(person, viewModel, onClick = { onOpen(person.id) }, modifier = Modifier.animateItem())
                }
            }
        }
    }
}

@Composable
private fun PersonTile(person: Person, viewModel: PeopleViewModel, onClick: () -> Unit, modifier: Modifier) {
    val portrait by produceState<ImageBitmap?>(null, person.id) { value = viewModel.portrait(person.id) }
    val name = person.name.ifEmpty { stringResource(Res.string.people_unnamed) }
    Column(
        modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(4.dp)
            .alpha(if (person.isHidden) 0.5f else 1f),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(92.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            portrait?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                ?: Icon(Icons.Outlined.Face, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            name,
            style = MaterialTheme.typography.titleSmall,
            color = if (person.name.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp)
        )
        Text(
            stringResource(Res.string.people_photos, person.photos),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
