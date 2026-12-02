package com.veyro.vpn.ui.components

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class MapViewportTest {
    @Test fun zoomKeepsThePointUnderTheGesture() {
        val point = Offset(.6f, .6f)
        val viewport = Offset(400f, 200f)
        val original = MapViewport()
        val zoomed = original.transform(point - Offset(.5f, .5f), Offset.Zero, 3f)
        assertEquals(240f, zoomed.project(point, viewport).x, .01f)
        assertEquals(120f, zoomed.project(point, viewport).y, .01f)
    }

    @Test fun dragCannotMoveTheWorldOutsideTheFrame() {
        val zoomed = MapViewport(scale = 2f)
        val moved = zoomed.transform(Offset.Zero, Offset(10f, -10f), 1f)
        assertEquals(Offset(.25f, .75f), moved.center)
        assertEquals(MapViewport(), moved.transform(Offset.Zero, Offset.Zero, .01f))
    }
}
