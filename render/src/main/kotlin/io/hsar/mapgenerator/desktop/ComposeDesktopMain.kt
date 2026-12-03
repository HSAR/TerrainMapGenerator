package io.hsar.mapgenerator.desktop

fun main(arguments: Array<String>) {
    configureComposeDesktopRendering()
    val effectiveArguments = composeDesktopArguments(arguments)
    io.hsar.mapgenerator.commandline.main(effectiveArguments)
    if (exitsAfterDesktopCommand(effectiveArguments)) kotlin.system.exitProcess(0)
}

internal fun composeDesktopArguments(arguments: Array<String>) =
    arguments.takeIf(Array<String>::isNotEmpty) ?: arrayOf("show-gui")

// KorGE returns after spawning its window thread, which owns the viewer lifetime.
internal fun exitsAfterDesktopCommand(arguments: Array<String>) = arguments.firstOrNull() != "show-gui"

internal fun configureComposeDesktopRendering(properties: java.util.Properties = System.getProperties()) {
    if (properties.getProperty("skiko.gpu.resourceCacheLimit").isNullOrBlank()) {
        properties.setProperty("skiko.gpu.resourceCacheLimit", "512M")
    }
}
