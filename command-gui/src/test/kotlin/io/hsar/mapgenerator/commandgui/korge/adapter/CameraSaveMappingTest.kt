package io.hsar.mapgenerator.commandgui.korge.adapter

import io.hsar.mapgenerator.commandgui.MapViewerSavedCamera
import io.hsar.mapgenerator.commandgui.geometryFor
import io.hsar.mapgenerator.commandgui.korge.interaction.CameraViewport
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.awt.image.BufferedImage

class CameraSaveMappingTest {
    @Test
    fun `legacy startup fits the map when the save has no camera`() {
        val width = 800
        val height = 600
        val geometry = geometryFor(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB))

        val viewport = CameraViewport.centeredOnMap(
            geometry, width, height, width, height,
            zoom = CameraViewport.fitZoomToViewport(width, height, width, height),
        )

        assertEquals(0.95, viewport.zoom, 0.0001)
    }

    @Test
    fun `restores an off center saved camera in the padded legacy viewport`() {
        val geometry = geometryFor(BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB))
        val saved = MapViewerSavedCamera(0.25, 0.75, 1.5)

        val viewport = saved.toViewport(geometry, 400, 200, 800, 600)

        assertEquals(geometry.mapOffsetX + 100.0, viewport.centerX)
        assertEquals(geometry.mapOffsetY + 150.0, viewport.centerY)
        assertEquals(saved, viewport.toSavedCamera(geometry, 400, 200))
    }
}
