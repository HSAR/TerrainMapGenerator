package io.hsar.mapgenerator.desktop

import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.equalTo
import org.junit.jupiter.api.Test
import java.util.Properties

class ComposeDesktopMainTest {
    @Test
    fun `desktop launcher delegates an empty invocation to the shared default`() {
        // Arrange / Act
        val arguments = composeDesktopArguments(emptyArray())

        // Assert
        assertThat(arguments.toList(), equalTo(listOf("show-gui")))
    }

    @Test
    fun `desktop launcher preserves explicit viewer fallback arguments`() {
        // Arrange
        val supplied = arrayOf("show-gui", "--viewer=korge")

        // Act / Assert
        assertThat(composeDesktopArguments(supplied).toList(), equalTo(supplied.toList()))
    }

    @Test
    fun `viewer commands own their lifetime while packaged smoke commands exit after completion`() {
        val defaultViewer = composeDesktopArguments(emptyArray())
        val fallback = composeDesktopArguments(arrayOf("show-gui", "--viewer=korge"))
        val smoke = composeDesktopArguments(arrayOf("portable-smoke", "--target", "test"))

        assertThat(exitsAfterDesktopCommand(defaultViewer), equalTo(false))
        assertThat(exitsAfterDesktopCommand(fallback), equalTo(false))
        assertThat(exitsAfterDesktopCommand(smoke), equalTo(true))
    }

    @Test
    fun `renderer cache receives a default without replacing explicit configuration`() {
        // Arrange
        val defaults = Properties()
        val explicit = Properties().apply { setProperty("skiko.gpu.resourceCacheLimit", "192M") }

        // Act
        configureComposeDesktopRendering(defaults)
        configureComposeDesktopRendering(explicit)

        // Assert
        assertThat(defaults.getProperty("skiko.gpu.resourceCacheLimit"), equalTo("512M"))
        assertThat(explicit.getProperty("skiko.gpu.resourceCacheLimit"), equalTo("192M"))
    }
}
