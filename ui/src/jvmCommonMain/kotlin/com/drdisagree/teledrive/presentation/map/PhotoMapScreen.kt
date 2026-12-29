package com.drdisagree.teledrive.presentation.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.media.PhotoCluster
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.presentation.components.FileThumbnail
import com.drdisagree.teledrive.presentation.components.LoadingState
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.platform.LocalPhotoLocationAccess
import com.drdisagree.teledrive.presentation.platform.LocalUrlOpener
import com.drdisagree.teledrive.presentation.playlist.BackButton
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_dismiss
import com.drdisagree.teledrive.resources.map_allow
import com.drdisagree.teledrive.resources.map_credit
import com.drdisagree.teledrive.resources.map_empty
import com.drdisagree.teledrive.resources.map_notice_ok
import com.drdisagree.teledrive.resources.map_notice_text
import com.drdisagree.teledrive.resources.map_notice_title
import com.drdisagree.teledrive.resources.map_photos_here
import com.drdisagree.teledrive.resources.map_read_remote
import com.drdisagree.teledrive.resources.map_read_remote_text
import com.drdisagree.teledrive.resources.map_reading
import com.drdisagree.teledrive.resources.map_title
import com.drdisagree.teledrive.resources.map_unread
import com.drdisagree.teledrive.resources.map_zoom_in
import com.drdisagree.teledrive.resources.map_zoom_out
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoMapScreen(
    onBack: () -> Unit,
    onOpenFile: (String, PreviewSequence) -> Unit,
    viewModel: PhotoMapViewModel = koinViewModel()
) {
    val places by viewModel.places.collectAsStateWithLifecycle()
    val unread by viewModel.unread.collectAsStateWithLifecycle()
    val reading by viewModel.reading.collectAsStateWithLifecycle()
    val noticeSeen by viewModel.noticeSeen.collectAsStateWithLifecycle()
    val access = LocalPhotoLocationAccess.current
    var mayRead by remember { mutableStateOf(access?.granted != false) }
    var selected by remember { mutableStateOf<PhotoCluster?>(null) }
    val state = remember { MapState() }

    LaunchedEffect(mayRead) { if (mayRead) viewModel.read(localOnly = true) }

    GlassScaffold(
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(true),
                title = { GlassToolbarTitle { Text(stringResource(Res.string.map_title)) } },
                navigationIcon = { BackButton(onBack) }
            )
        }
    ) { padding ->
        when (noticeSeen) {
            null -> LoadingState(Modifier.padding(padding))
            false -> EmptyState(
                icon = Icons.Outlined.Map,
                title = stringResource(Res.string.map_notice_title),
                description = stringResource(Res.string.map_notice_text),
                actionLabel = stringResource(Res.string.map_notice_ok),
                onAction = viewModel::acceptNotice,
                modifier = Modifier.padding(padding)
            )

            true -> Box(Modifier.fillMaxSize()) {
                PhotoMap(state, places.orEmpty(), viewModel::tile, onSelect = { selected = it })
                Column(
                    modifier = Modifier.align(Alignment.TopCenter).padding(padding).padding(12.dp).widthIn(max = 560.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MapStatus(
                        empty = places?.isEmpty() == true,
                        unread = unread,
                        reading = reading,
                        mayRead = mayRead,
                        onAllow = { access?.request { mayRead = it } },
                        onReadRemote = { viewModel.read(localOnly = false) }
                    )
                }
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(12.dp)
                ) {
                    MapButtons(state, Modifier.align(Alignment.End))
                    selected?.let { cluster ->
                        Spacer(Modifier.height(12.dp))
                        PhotosHere(cluster, viewModel, onOpenFile, onClose = { selected = null })
                    }
                    Spacer(Modifier.height(6.dp))
                    val opener = LocalUrlOpener.current
                    Text(
                        stringResource(Res.string.map_credit),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Black,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .background(Color.White.copy(alpha = 0.8f))
                            .clickable { opener.open("https://www.openstreetmap.org/copyright") }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MapStatus(
    empty: Boolean,
    unread: Int,
    reading: Int?,
    mayRead: Boolean,
    onAllow: () -> Unit,
    onReadRemote: () -> Unit
) {
    if (reading == null && unread == 0 && !empty) return
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 3.dp) {
        Row(Modifier.padding(start = 18.dp, top = 8.dp, end = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        reading != null -> stringResource(Res.string.map_reading, reading)
                        empty -> stringResource(Res.string.map_empty)
                        else -> stringResource(Res.string.map_unread, unread)
                    }
                )
                if (reading == null && unread > 0 && mayRead) {
                    Text(
                        stringResource(Res.string.map_read_remote_text),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            when {
                reading != null -> CircularProgressIndicator(Modifier.padding(8.dp).size(24.dp), strokeWidth = 2.dp)
                !mayRead -> TextButton(onClick = onAllow) { Text(stringResource(Res.string.map_allow)) }
                unread > 0 -> TextButton(onClick = onReadRemote) { Text(stringResource(Res.string.map_read_remote)) }
            }
        }
    }
}

@Composable
private fun MapButtons(state: MapState, modifier: Modifier) {
    val tile = tileSize()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FilledTonalIconButton(onClick = { state.zoomBy(1.0, tile) }) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(Res.string.map_zoom_in))
        }
        FilledTonalIconButton(onClick = { state.zoomBy(-1.0, tile) }) {
            Icon(Icons.Filled.Remove, contentDescription = stringResource(Res.string.map_zoom_out))
        }
    }
}

@Composable
private fun PhotosHere(
    cluster: PhotoCluster,
    viewModel: PhotoMapViewModel,
    onOpenFile: (String, PreviewSequence) -> Unit,
    onClose: () -> Unit
) {
    val files by remember(cluster) { viewModel.observeFiles(cluster.fileIds.take(MAX_SHOWN)) }
        .collectAsStateWithLifecycle(emptyList())
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 4.dp) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Row(Modifier.padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.map_photos_here, cluster.fileIds.size),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.common_dismiss))
                }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(files, key = { it.id }) { file ->
                    FileThumbnail(
                        file,
                        Modifier
                            .size(104.dp)
                            .clip(MaterialTheme.shapes.large)
                            .clickable { onOpenFile(file.id, viewModel.sequenceOf(files)) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

private const val MAX_SHOWN = 300
