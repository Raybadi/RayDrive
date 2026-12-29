package com.drdisagree.teledrive.presentation.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.drdisagree.teledrive.core.media.MapTiles
import com.drdisagree.teledrive.core.media.PhotoCluster
import com.drdisagree.teledrive.core.media.PhotoClusters
import com.drdisagree.teledrive.core.media.ThumbnailModel
import com.drdisagree.teledrive.domain.model.PhotoPlace
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.map_photos_here
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** One tile of the map covers 256 dp, so writing on it has the same size on every screen. */
@Composable
internal fun tileSize(): Float = with(LocalDensity.current) { 256.dp.toPx() }

@Composable
internal fun PhotoMap(
    state: MapState,
    places: List<PhotoPlace>,
    loadTile: suspend (MapTiles.Tile) -> ImageBitmap?,
    onSelect: (PhotoCluster) -> Unit,
    modifier: Modifier = Modifier
) {
    val tile = tileSize()
    val loaded = remember { mutableStateMapOf<MapTiles.Tile, ImageBitmap>() }
    val level = state.zoom.roundToInt()
    val visible = visibleTiles(state, level, tile)
    var fitted by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.size, places.isNotEmpty()) {
        if (!fitted && places.isNotEmpty() && state.size != IntSize.Zero) {
            state.fit(places, tile)
            fitted = true
        }
    }
    LaunchedEffect(visible) {
        if (loaded.size > MAX_LOADED) (loaded.keys - visible.toSet()).toList().forEach(loaded::remove)
        // Waits a moment, so flying across the map does not fetch everything on the way.
        delay(SETTLE_MS.milliseconds)
        visible.filter { it !in loaded }.forEach { wanted -> launch { loadTile(wanted)?.let { loaded[wanted] = it } } }
    }

    Box(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .background(Water)
            .onSizeChanged { state.size = it }
            .pointerInput(tile) {
                detectTransformGestures { at, pan, zoom, _ ->
                    state.moveBy(pan, tile)
                    if (zoom != 1f) state.zoomBy(log2(zoom.toDouble()), at, tile)
                }
            }
            .pointerInput(tile) { detectTapGestures(onDoubleTap = { state.zoomBy(1.0, it, tile) }) }
            .pointerInput(tile) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        val change = event.changes.first()
                        state.zoomBy(-change.scrollDelta.y * WHEEL_STEP, change.position, tile)
                        change.consume()
                    }
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            visible.forEach { wanted ->
                val count = 1 shl wanted.zoom
                val from = state.onScreen(wanted.x / count.toDouble(), wanted.y / count.toDouble(), tile)
                val to = state.onScreen((wanted.x + 1) / count.toDouble(), (wanted.y + 1) / count.toDouble(), tile)
                val target = IntOffset(from.x.roundToInt(), from.y.roundToInt())
                val size = IntSize(to.x.roundToInt() - target.x, to.y.roundToInt() - target.y)
                drawTile(wanted, loaded, target, size)
            }
        }
        val clusters = remember(places, level) { PhotoClusters.of(places, CELL_TILES / (1 shl level)) }
        val half = with(LocalDensity.current) { (MARKER / 2).toPx() }
        clusters.forEach { cluster ->
            val at = state.onScreen(cluster.x, cluster.y, tile)
            val near = at.x in -half * 2..state.size.width + half * 2 && at.y in -half * 2..state.size.height + half * 2
            if (near) {
                key(cluster.fileIds.first()) {
                    Marker(
                        cluster,
                        Modifier.offset { IntOffset((at.x - half).roundToInt(), (at.y - half).roundToInt()) },
                        onClick = { onSelect(cluster) }
                    )
                }
            }
        }
    }
}

/** A piece that is still on its way is stood in for by a part of a coarser one. */
private fun DrawScope.drawTile(
    wanted: MapTiles.Tile,
    loaded: Map<MapTiles.Tile, ImageBitmap>,
    target: IntOffset,
    size: IntSize
) {
    for (up in 0..minOf(MAX_STAND_IN, wanted.zoom)) {
        val image = loaded[MapTiles.Tile(wanted.zoom - up, wanted.x shr up, wanted.y shr up)] ?: continue
        val part = image.width shr up
        if (part == 0) return
        val mask = (1 shl up) - 1
        drawImage(
            image,
            srcOffset = IntOffset((wanted.x and mask) * part, (wanted.y and mask) * part),
            srcSize = IntSize(part, part),
            dstOffset = target,
            dstSize = size
        )
        return
    }
}

private fun visibleTiles(state: MapState, level: Int, tile: Float): List<MapTiles.Tile> {
    if (state.size == IntSize.Zero) return emptyList()
    val world = state.world(tile)
    val count = 1 shl level
    fun range(middle: Double, length: Int): IntRange {
        val from = floor((middle - length / 2 / world) * count).toInt()
        val to = floor((middle + length / 2 / world) * count).toInt()
        return from.coerceIn(0, count - 1)..to.coerceIn(0, count - 1)
    }
    return range(state.y, state.size.height).flatMap { y ->
        range(state.x, state.size.width).map { x -> MapTiles.Tile(level, x, y) }
    }
}

@Composable
private fun Marker(cluster: PhotoCluster, modifier: Modifier, onClick: () -> Unit) {
    val label = stringResource(Res.string.map_photos_here, cluster.fileIds.size)
    Box(modifier.size(MARKER).semantics { contentDescription = label }) {
        AsyncImage(
            model = ThumbnailModel(cluster.fileIds.first()),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .shadow(4.dp, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .border(2.5.dp, Color.White, RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClick = onClick)
        )
        if (cluster.fileIds.size > 1) {
            Text(
                Formatters.badgeCount(cluster.fileIds.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 6.dp, y = (-6).dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

private val MARKER = 52.dp
private val Water = Color(0xFFAAD3DF)
private const val CELL_TILES = 0.28
private const val MAX_STAND_IN = 5
private const val MAX_LOADED = 160
private const val SETTLE_MS = 120
private const val WHEEL_STEP = 0.25
