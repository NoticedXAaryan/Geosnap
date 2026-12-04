package com.geosnap.app.core.map

import org.junit.Assert.assertEquals
import org.junit.Test

class PinClusteringTest {
    private val a = MapPin("a", 18.5204, 73.8567)
    private val b = MapPin("b", 18.5206, 73.8569) // ~30 m from a
    private val far = MapPin("far", 19.0760, 72.8777) // Mumbai, ~120 km away

    @Test fun nearbyPinsMergeWhenZoomedOut() {
        val clusters = PinClustering.cluster(listOf(a, b, far), zoom = 10.0, density = 2f)
        assertEquals(2, clusters.size)
        assertEquals(listOf("a", "b"), clusters[0].pins.map { it.id })
        assertEquals("a", clusters[0].lead.id)
    }

    @Test fun nearbyPinsSplitWhenZoomedIn() {
        val clusters = PinClustering.cluster(listOf(a, b, far), zoom = 19.0, density = 2f)
        assertEquals(3, clusters.size)
    }

    @Test fun everythingMergesAtWorldZoom() {
        assertEquals(1, PinClustering.cluster(listOf(a, b, far), zoom = 2.0, density = 2f).size)
    }

    @Test fun emptyInputGivesNoClusters() {
        assertEquals(0, PinClustering.cluster(emptyList(), zoom = 12.0, density = 2f).size)
    }
}
