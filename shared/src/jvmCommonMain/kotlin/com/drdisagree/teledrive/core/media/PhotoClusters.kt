package com.drdisagree.teledrive.core.media

import com.drdisagree.teledrive.domain.model.PhotoPlace
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/** The map as a square from 0 to 1, the way web maps lay out the world. */
object WebMercator {

    const val MAX_LATITUDE = 85.0511

    fun x(longitude: Double): Double = (longitude + 180) / 360

    fun y(latitude: Double): Double {
        val radians = Math.toRadians(latitude.coerceIn(-MAX_LATITUDE, MAX_LATITUDE))
        return (1 - ln(tan(radians) + 1 / cos(radians)) / PI) / 2
    }
}

/** Photos close to each other on screen; [x] and [y] are its middle on the map from 0 to 1. */
data class PhotoCluster(val x: Double, val y: Double, val fileIds: List<String>)

object PhotoClusters {

    /** [cell] is the size of a group as a part of the whole map. */
    fun of(places: List<PhotoPlace>, cell: Double): List<PhotoCluster> = places
        .map { Triple(WebMercator.x(it.longitude), WebMercator.y(it.latitude), it.fileId) }
        .groupBy { (x, y) -> floor(x / cell).toLong() to floor(y / cell).toLong() }
        .map { (_, group) ->
            PhotoCluster(group.sumOf { it.first } / group.size, group.sumOf { it.second } / group.size, group.map { it.third })
        }
}
