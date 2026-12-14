package pt.mcampilho.atestar.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GeoTest {
    @Test fun zeroDistance() = assertEquals(0.0, Geo.haversineKm(38.7, -9.1, 38.7, -9.1), 1e-9)

    @Test fun lisbonToPorto() {
        // Lisbon (38.7223, -9.1393) to Porto (41.1579, -8.6291): about 274 km great-circle.
        assertEquals(274.0, Geo.haversineKm(38.7223, -9.1393, 41.1579, -8.6291), 2.0)
    }

    @Test fun portugalBounds() {
        assertTrue(Geo.isInPortugal(38.7, -9.1))      // Lisbon
        assertTrue(Geo.isInPortugal(32.65, -16.9))    // Funchal
        assertTrue(Geo.isInPortugal(37.74, -25.67))   // Ponta Delgada
        assertFalse(Geo.isInPortugal(0.0, 0.0))
        assertFalse(Geo.isInPortugal(40.4, -3.7))     // Madrid
    }
}
