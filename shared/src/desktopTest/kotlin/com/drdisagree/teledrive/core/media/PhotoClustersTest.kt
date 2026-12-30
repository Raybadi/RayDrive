package com.drdisagree.teledrive.core.media

import com.drdisagree.teledrive.domain.model.PhotoPlace
import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoClustersTest {

    @Test
    fun `the world fits into the square the way map tiles expect`() {
        assertEquals(0.5, WebMercator.x(0.0), 1e-9)
        assertEquals(0.5, WebMercator.y(0.0), 1e-9)
        assertEquals(0.0, WebMercator.y(WebMercator.MAX_LATITUDE), 1e-6)
        // Tile 13/6526/4236 holds Monas in Jakarta.
        assertEquals(6526, (WebMercator.x(106.8272) * (1 shl 13)).toInt())
        assertEquals(4236, (WebMercator.y(-6.1754) * (1 shl 13)).toInt())
    }

    @Test
    fun `near photos share a group and far ones do not`() {
        val places = listOf(PhotoPlace("a", -6.17, 106.82), PhotoPlace("b", -6.18, 106.83), PhotoPlace("c", -8.65, 115.2))
        val groups = PhotoClusters.of(places, 1.0 / 64)
        assertEquals(listOf(1, 2), groups.map { it.fileIds.size }.sorted())
        assertEquals(3, PhotoClusters.of(places, 1e-7).size)
    }
}
