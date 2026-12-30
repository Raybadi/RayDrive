package com.drdisagree.teledrive.presentation.map

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.drdisagree.teledrive.core.media.WebMercator
import com.drdisagree.teledrive.domain.model.PhotoPlace
import kotlin.math.log2
import kotlin.math.pow

/** Where the map looks: the middle as a part of the world from 0 to 1, and how close. */
@Stable
class MapState {

    var x by mutableStateOf(0.5)
        private set
    var y by mutableStateOf(0.45)
        private set
    var zoom by mutableStateOf(3.0)
        private set
    var size by mutableStateOf(IntSize.Zero)

    /** The width of the whole world in pixels; [tile] is how large one tile is drawn. */
    fun world(tile: Float): Double = tile * 2.0.pow(zoom)

    fun moveBy(pan: Offset, tile: Float) {
        val world = world(tile)
        x = (x - pan.x / world).coerceIn(0.0, 1.0)
        y = (y - pan.y / world).coerceIn(0.0, 1.0)
    }

    /** Keeps the place under [at] where it is. */
    fun zoomBy(change: Double, at: Offset, tile: Float) {
        val target = (zoom + change).coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (target == zoom) return
        val from = Offset(at.x - size.width / 2f, at.y - size.height / 2f)
        val before = world(tile)
        zoom = target
        val after = world(tile)
        x = (x + from.x / before - from.x / after).coerceIn(0.0, 1.0)
        y = (y + from.y / before - from.y / after).coerceIn(0.0, 1.0)
    }

    fun zoomBy(change: Double, tile: Float) = zoomBy(change, Offset(size.width / 2f, size.height / 2f), tile)

    /** Shows all of [places] with some room around them. */
    fun fit(places: List<PhotoPlace>, tile: Float) {
        if (places.isEmpty() || size == IntSize.Zero) return
        val xs = places.map { WebMercator.x(it.longitude) }
        val ys = places.map { WebMercator.y(it.latitude) }
        x = (xs.min() + xs.max()) / 2
        y = (ys.min() + ys.max()) / 2
        val width = (xs.max() - xs.min()).coerceAtLeast(SMALLEST)
        val height = (ys.max() - ys.min()).coerceAtLeast(SMALLEST)
        val scale = minOf(size.width * ROOM / width, size.height * ROOM / height)
        zoom = log2(scale / tile).coerceIn(MIN_ZOOM, FIT_ZOOM)
    }

    fun onScreen(worldX: Double, worldY: Double, tile: Float): Offset {
        val world = world(tile)
        return Offset(
            ((worldX - x) * world + size.width / 2).toFloat(),
            ((worldY - y) * world + size.height / 2).toFloat()
        )
    }

    private companion object {
        const val MIN_ZOOM = 2.0
        const val MAX_ZOOM = 18.0
        const val FIT_ZOOM = 14.0
        const val ROOM = 0.7
        const val SMALLEST = 1e-6
    }
}
