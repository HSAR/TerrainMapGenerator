package io.hsar.mapgenerator.commandgui.save

import io.hsar.mapgenerator.commandgui.geometryFor
import io.hsar.mapgenerator.commandgui.MapCoordinate
import io.hsar.mapgenerator.commandgui.MapViewport
import io.hsar.mapgenerator.commandgui.ViewerPoint
import io.hsar.mapgenerator.commandgui.operation.*
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.equalTo
import org.hamcrest.Matchers.not
import org.junit.jupiter.api.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.util.*

class MapThumbnailRendererTest {
    @Test
    fun `operation thumbnail uses camera pan to select the rendered crop`() {
        val mapImage = BufferedImage(100, 50, BufferedImage.TYPE_INT_RGB).also { image ->
            image.createGraphics().apply {
                color = Color.RED
                fillRect(0, 0, 50, 50)
                color = Color.BLUE
                fillRect(50, 0, 50, 50)
                dispose()
            }
        }
        val geometry = geometryFor(mapImage)
        val leftViewport = viewportFor(geometry.mapOffsetX + 25.0, geometry.mapOffsetY + 25.0, geometry.backgroundWidth, geometry.backgroundHeight)
        val rightViewport = viewportFor(geometry.mapOffsetX + 75.0, geometry.mapOffsetY + 25.0, geometry.backgroundWidth, geometry.backgroundHeight)

        val leftThumbnail = MapThumbnailRenderer().renderOperationThumbnail(mapImage, geometry, leftViewport, null, OperationContent.EMPTY, outputWidth = 50)
        val rightThumbnail = MapThumbnailRenderer().renderOperationThumbnail(mapImage, geometry, rightViewport, null, OperationContent.EMPTY, outputWidth = 50)

        assertThat(leftThumbnail.getRGB(25, 25), not(equalTo(rightThumbnail.getRGB(25, 25))))
    }

    @Test
    fun `operation thumbnail includes persistent unit and drawing snapshots`() {
        val mapImage = BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB).also { image ->
            image.createGraphics().apply {
                color = Color.WHITE
                fillRect(0, 0, 100, 100)
                dispose()
            }
        }
        val geometry = geometryFor(mapImage)
        val viewport = viewportFor(geometry.mapOffsetX + 50.0, geometry.mapOffsetY + 50.0, geometry.backgroundWidth, geometry.backgroundHeight, 100, 100)
        val unitTemplate = OperationUnitTemplate(
            id = OperationUnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000001")),
            name = "Red Unit",
            image = fixtureImage(8, 8) { _, _ -> Color.RED.rgb },
            index = 0,
        )
        val objects = listOf(
            OperationDrawingObject(
                id = OperationObjectId(UUID.fromString("00000000-0000-0000-0000-000000000002")),
                drawing = OperationRectangleDrawing(
                    start = OperationDrawingPoint(0.1, 0.1),
                    end = OperationDrawingPoint(0.9, 0.9),
                    colour = OperationArgb(Color.GREEN.rgb),
                ),
            ),
            OperationUnit(
                id = OperationObjectId(UUID.fromString("00000000-0000-0000-0000-000000000003")),
                unitTemplateId = unitTemplate.id,
                instanceName = "Red Unit",
                destroyed = false,
                facingDegrees = null,
                coordinate = MapCoordinate(0.5, 0.5),
                normalizedWidth = 0.2,
                normalizedHeight = 0.2,
            ),
        )

        val thumbnail = MapThumbnailRenderer().renderOperationThumbnail(mapImage, geometry, viewport, null, OperationContent(objects = objects, unitTemplates = listOf(unitTemplate)), outputWidth = 100)

        assertThat(thumbnail.getRGB(50, 50), equalTo(Color.RED.rgb))
        assertThat(thumbnail.getRGB(10, 10), not(equalTo(Color.WHITE.rgb)))
    }

    private fun viewportFor(
        centerX: Double,
        centerY: Double,
        worldWidth: Int,
        worldHeight: Int,
        viewportWidth: Int = 50,
        viewportHeight: Int = 50,
    ) = MapViewport(
        center = ViewerPoint(centerX, centerY),
        zoom = 1.0,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
        worldWidth = worldWidth.toDouble(),
        worldHeight = worldHeight.toDouble(),
    )
}
