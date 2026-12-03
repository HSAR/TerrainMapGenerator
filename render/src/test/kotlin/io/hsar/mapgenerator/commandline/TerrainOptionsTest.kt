package io.hsar.mapgenerator.commandline

import com.beust.jcommander.JCommander
import io.hsar.mapgenerator.TerrainMapGenerator
import io.hsar.mapgenerator.contourgenerator.TerrainProfile
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class TerrainOptionsTest {
    @Test
    fun `CLI terrain flags reach the generator and feedback`() {
        val command = object : Command("test") { override fun run() = Unit }
        JCommander.newBuilder().addObject(command).build()
            .parse("--biome", "ridged-badlands", "--noise-scale", "800", "--seed", "42")

        val options = command.configuredTerrainOptions
        val generator = TerrainMapGenerator(2.0, 20.0, 24, 32, seed = 42,
            terrainProfile = options.profile, noiseScale = options.noiseScale)

        assertEquals(TerrainProfile.RIDGED_BADLANDS, generator.resolvedTerrainProfile)
        assertEquals(800.0, options.noiseScale)
        assertEquals("Topography: seed=42, biome=ridged-badlands, noise-scale=800.0 metres", options.feedback(42))
        assertEquals(32, generator.generateContourImage().width)
    }

    @Test
    fun `unspecified biome is selected reproducibly from the seed`() {
        val options = TerrainOptions()
        assertEquals(TerrainProfile.SEEDED, options.profile)
        assertEquals(options.feedback(73), options.feedback(73))
        assertFalse(options.feedback(73).contains("biome=seeded"))
    }

    @Test
    fun `profile aliases and invalid settings are handled explicitly`() {
        assertEquals(TerrainProfile.ROLLING_PLAINS, TerrainProfileConverter().convert("rolling-plains"))
        assertEquals(TerrainProfile.ALPINE, TerrainProfileConverter().convert("ALPINE"))
        assertThrows(IllegalArgumentException::class.java) { TerrainOptions(noiseScale = Double.NaN) }
        assertThrows(IllegalArgumentException::class.java) { TerrainOptions(noiseScale = -1.0) }
    }
}
