package io.hsar.mapgenerator.commandline

import com.beust.jcommander.IStringConverter
import com.beust.jcommander.ParameterException
import io.hsar.mapgenerator.contourgenerator.TerrainProfile

class TerrainProfileConverter : IStringConverter<TerrainProfile> {
    override fun convert(value: String): TerrainProfile =
        TerrainProfile.entries.firstOrNull { it.name.equals(value.replace('-', '_'), ignoreCase = true) }
            ?: throw ParameterException("Unknown biome '$value'. Use seeded, rolling-plains, uplands, alpine, or ridged-badlands.")
}

internal data class TerrainOptions(
    val profile: TerrainProfile = TerrainProfile.SEEDED,
    val noiseScale: Double = 1_750.0,
) {
    init {
        require(noiseScale.isFinite() && noiseScale > 0.0) { "Noise scale must be finite and positive." }
    }

    fun feedback(seed: Long): String =
        "Topography: seed=$seed, biome=${profile.resolve(seed).name.lowercase().replace('_', '-')}, noise-scale=$noiseScale metres"
}
