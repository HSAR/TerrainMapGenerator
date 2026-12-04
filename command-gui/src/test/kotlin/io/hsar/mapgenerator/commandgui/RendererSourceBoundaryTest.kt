package io.hsar.mapgenerator.commandgui

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

class RendererSourceBoundaryTest {
    @Test
    fun `production sources no longer reference KorGE`() {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .first { Files.isRegularFile(it.resolve("settings.gradle.kts")) }
        val modules = listOf("command-gui", "command-gui-compose", "render")
        val legacyDirectory = root.resolve("command-gui/src/main/kotlin/io/hsar/mapgenerator/commandgui/korge")
        val reference = Regex("""\b(?:korlibs|com\.soywiz\.korge|io\.hsar\.mapgenerator\.commandgui\.korge)\b""")
        assertTrue(Files.notExists(legacyDirectory), "KorGE source directory must be removed")

        val violations = modules.flatMap { module ->
            val source = root.resolve("$module/src/main/kotlin")
            Files.walk(source).use { paths ->
                paths.filter { Files.isRegularFile(it) && it.toString().endsWith(".kt") }
                    .toList()
                    .flatMap { file ->
                        Files.readAllLines(file).mapIndexedNotNull { index, line ->
                            if (reference.containsMatchIn(line)) "${root.relativize(file)}:${index + 1}: $line"
                            else null
                        }
                    }
            }
        }

        assertTrue(violations.isEmpty(), violations.joinToString("\n"))
    }
}
