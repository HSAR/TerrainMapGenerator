package io.hsar.mapgenerator.commandgui

import io.hsar.mapgenerator.image.Palette
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO

class MapViewerAppIconExporterTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun `exports the marker as a transparent square PNG`() {
        val target = directory.resolve("icons/oct.png")

        MapViewerAppIconExporter.export(target, 256)
        val image = ImageIO.read(target.toFile())

        assertEquals(256, image.width)
        assertEquals(256, image.height)
        assertEquals(0, image.getRGB(0, 0) ushr 24)
        assertEquals(Palette.Colours.RED.rgb, image.getRGB(128, 80))
        assertEquals(230, image.getRGB(33, 33) ushr 24)
    }

    @Test
    fun `rejects invalid sizes before creating the destination`() {
        val target = directory.resolve("invalid/oct.png")

        listOf(-1, 0, 255).forEach { size ->
            assertThrows(IllegalArgumentException::class.java) { MapViewerAppIconExporter.export(target, size) }
        }

        assertEquals(false, Files.exists(target.parent))
    }
}
