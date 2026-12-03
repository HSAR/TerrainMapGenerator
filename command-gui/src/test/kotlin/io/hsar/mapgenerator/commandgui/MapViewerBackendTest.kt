package io.hsar.mapgenerator.commandgui

import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.equalTo
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.awt.image.BufferedImage

class MapViewerBackendTest {
    @Test
    fun `compose is the public facade default while KorGE remains explicit`() {
        // Arrange / Act / Assert
        assertThat(MapViewerBackend.DEFAULT, equalTo(MapViewerBackend.COMPOSE))
        assertThat(MapViewerBackend.fromCliName("korge"), equalTo(MapViewerBackend.KORGE))
    }

    @Test
    fun `missing default Compose provider fails explicitly instead of silently falling back`() {
        // Arrange
        val frame = MapViewerFrame(
            renderMap = { MapViewerRenderData(BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)) },
        )

        // Act
        val error = assertThrows<IllegalStateException>(frame::showWindow)

        // Assert
        assertThat(error.message, equalTo("Compose viewer is not available. Ensure command-gui-compose is on the runtime classpath."))
    }


    @Test
    fun `parses viewer names without case sensitivity`() {
        // Arrange / Act
        val backend = MapViewerBackend.fromCliName("Compose")

        // Assert
        assertThat(backend, equalTo(MapViewerBackend.COMPOSE))
    }

    @Test
    fun `rejects unknown viewer names with accepted values`() {
        // Arrange / Act
        val error = assertThrows<IllegalArgumentException> {
            MapViewerBackend.fromCliName("unknown")
        }

        // Assert
        assertThat(error.message?.contains("korge, compose"), equalTo(true))
    }
}
