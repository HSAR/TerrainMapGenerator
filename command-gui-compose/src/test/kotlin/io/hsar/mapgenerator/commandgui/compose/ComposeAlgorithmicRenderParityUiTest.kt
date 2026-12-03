package io.hsar.mapgenerator.commandgui.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.hsar.mapgenerator.commandgui.MapCoordinate
import io.hsar.mapgenerator.commandgui.MapViewerDisplaySettings
import io.hsar.mapgenerator.commandgui.MapViewerRenderData
import io.hsar.mapgenerator.commandgui.MapViewerSaveRepository
import io.hsar.mapgenerator.commandgui.MapViewerSavedCamera
import io.hsar.mapgenerator.commandgui.MapViewerSettings
import io.hsar.mapgenerator.commandgui.operation.OperationArgb
import io.hsar.mapgenerator.commandgui.operation.OperationChangeSet
import io.hsar.mapgenerator.commandgui.operation.OperationDocument
import io.hsar.mapgenerator.commandgui.operation.OperationDrawingObject
import io.hsar.mapgenerator.commandgui.operation.OperationDrawingPoint
import io.hsar.mapgenerator.commandgui.operation.OperationFireArcDisplayMode
import io.hsar.mapgenerator.commandgui.operation.OperationGraphic
import io.hsar.mapgenerator.commandgui.operation.OperationGraphicTemplate
import io.hsar.mapgenerator.commandgui.operation.OperationGraphicTemplateId
import io.hsar.mapgenerator.commandgui.operation.OperationLineDrawing
import io.hsar.mapgenerator.commandgui.operation.OperationObjectId
import io.hsar.mapgenerator.commandgui.operation.OperationTimeline
import io.hsar.mapgenerator.commandgui.operation.OperationUnit
import io.hsar.mapgenerator.commandgui.operation.OperationUnitTemplate
import io.hsar.mapgenerator.commandgui.operation.OperationUnitTemplateId
import io.hsar.mapgenerator.commandgui.operation.OperationValueChange
import io.hsar.mapgenerator.commandgui.operation.recordChange
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.closeTo
import org.hamcrest.Matchers.equalTo
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.api.io.TempDir
import java.awt.image.BufferedImage
import java.nio.file.Path
import java.time.Instant
import java.util.UUID

@OptIn(ExperimentalTestApi::class)
class ComposeAlgorithmicRenderParityUiTest {
    @TempDir
    lateinit var directory: Path

    @ParameterizedTest
    @CsvSource("0.5,1.0", "1.0,1.25", "4.0,1.5")
    fun `production map output satisfies generated geometry and layer invariants`(zoom: Double, density: Float) = runComposeUiTest {
        val document = probeDocument(zoom)

        setContent {
            CompositionLocalProvider(LocalDensity provides Density(density)) {
                NordTheme {
                    Box(Modifier.size(800.dp, 600.dp)) {
                        ViewerWorkspace(
                            initialMap = ComposeActiveMap(document),
                            repository = MapViewerSaveRepository(directory),
                            initialDisplaySettings = MapViewerDisplaySettings(
                                unitIconSizePx = 32.0,
                                fireArcDisplayMode = OperationFireArcDisplayMode.None,
                            ),
                            onUnitIconSizeChanged = { it },
                            onDestroyedUnitDisplayModeChanged = { it },
                            onFireArcDisplayModeChanged = { it },
                            onReturnToLaunchpad = {},
                            onExitProgram = {},
                            onCloseRequestHandlerChanged = {},
                            modalHost = ComposeModalHostState(),
                            filePicker = ComposeFilePicker(null),
                        )
                    }
                }
            }
        }

        waitUntil(timeoutMillis = 10_000) {
            onNodeWithTag("operation-map").captureToImage().toPixelMap().colourBounds(CYAN)?.pixelCount?.let { it > 100 } == true
        }
        val pixels = onNodeWithTag("operation-map").captureToImage().toPixelMap()
        val unit = requireNotNull(pixels.colourBounds(CYAN))
        val graphic = requireNotNull(pixels.colourBounds(YELLOW))
        val drawing = requireNotNull(pixels.colourBounds(RED))

        assertThat(unit.width.toDouble(), closeTo(32.0, 2.0))
        assertThat(unit.height.toDouble(), closeTo(32.0, 2.0))
        assertThat(graphic.centreX, closeTo(unit.centreX, 1.5))
        assertThat(graphic.centreY, closeTo(unit.centreY, 1.5))
        assertThat(graphic.width.toDouble(), closeTo(80.0 * zoom, 3.0))
        assertThat(graphic.height.toDouble(), closeTo(40.0 * zoom, 3.0))
        assertThat(drawing.pixelCount > 0, equalTo(true))
        assertThat(pixels[unit.centreX.toInt(), unit.centreY.toInt()].near(CYAN), equalTo(true))
    }

    private fun probeDocument(zoom: Double): OperationDocument {
        val unitTemplate = OperationUnitTemplate(UNIT_TEMPLATE_ID, "Cyan", solidImage(16, 16, 0xff00ffff.toInt()), 0)
        val graphicTemplate = OperationGraphicTemplate(GRAPHIC_TEMPLATE_ID, "Yellow", solidImage(16, 8, 0xffffff00.toInt()), 0, .4, .4)
        val drawing = OperationDrawingObject(
            OperationObjectId(UUID(0, 3)),
            OperationLineDrawing(OperationDrawingPoint(.1, .1), OperationDrawingPoint(.9, .9), OperationArgb.of(255, 255, 0, 0)),
        )
        val graphic = OperationGraphic(OperationObjectId(UUID(0, 4)), GRAPHIC_TEMPLATE_ID, "Graphic", MapCoordinate(.5, .5), .4, .4)
        val unit = OperationUnit(OperationObjectId(UUID(0, 5)), UNIT_TEMPLATE_ID, "Unit", false, null, MapCoordinate(.5, .5), .05, .05)
        val timeline = OperationTimeline().recordChange(OperationChangeSet(
            unitTemplates = listOf(OperationValueChange(after = unitTemplate)),
            graphicTemplates = listOf(OperationValueChange(after = graphicTemplate)),
            objects = listOf(drawing, graphic, unit).map { OperationValueChange(after = it) },
        ))
        val map = solidImage(200, 100, 0xff203040.toInt())
        return OperationDocument(
            operationId = UUID(0, 1), operationName = "Parity", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
            settings = MapViewerSettings(operationName = "Parity", width = map.width, height = map.height),
            renderData = MapViewerRenderData(map), camera = MapViewerSavedCamera(.5, .5, zoom), timeline = timeline,
        )
    }

    private fun solidImage(width: Int, height: Int, argb: Int) =
        BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB).apply {
            val values = IntArray(width * height) { argb }
            setRGB(0, 0, width, height, values, 0, width)
        }

    private data class ColourBounds(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
        val pixelCount: Int,
    ) {
        val width get() = right - left + 1
        val height get() = bottom - top + 1
        val centreX get() = (left + right) * .5
        val centreY get() = (top + bottom) * .5
    }

    private fun androidx.compose.ui.graphics.PixelMap.colourBounds(target: Color): ColourBounds? {
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        var count = 0
        for (y in 0 until height) for (x in 0 until width) if (this[x, y].near(target)) {
            left = minOf(left, x)
            top = minOf(top, y)
            right = maxOf(right, x)
            bottom = maxOf(bottom, y)
            count += 1
        }
        return right.takeIf { it >= 0 }?.let { ColourBounds(left, top, right, bottom, count) }
    }

    private fun Color.near(other: Color) =
        kotlin.math.abs(red - other.red) <= .08f && kotlin.math.abs(green - other.green) <= .08f && kotlin.math.abs(blue - other.blue) <= .08f && alpha >= .85f

    private companion object {
        val UNIT_TEMPLATE_ID = OperationUnitTemplateId(UUID(0, 10))
        val GRAPHIC_TEMPLATE_ID = OperationGraphicTemplateId(UUID(0, 11))
        val CYAN = Color(0xff00ffff)
        val YELLOW = Color(0xffffff00)
        val RED = Color(0xffff0000)
    }
}
