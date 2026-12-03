package io.hsar.mapgenerator.desktop

fun main(arguments: Array<String>) {
    configureComposeDesktopRendering()
    val effectiveArguments = composeDesktopArguments(arguments)
    if (arguments.isEmpty()) {
        io.hsar.mapgenerator.commandline.main(effectiveArguments)
    } else {
        io.hsar.mapgenerator.commandline.main(effectiveArguments)
        kotlin.system.exitProcess(0)
    }
}

internal fun composeDesktopArguments(arguments: Array<String>) =
    arguments.takeIf(Array<String>::isNotEmpty) ?: arrayOf("show-gui")

internal fun configureComposeDesktopRendering(properties: java.util.Properties = System.getProperties()) {
    if (properties.getProperty("skiko.gpu.resourceCacheLimit").isNullOrBlank()) {
        properties.setProperty("skiko.gpu.resourceCacheLimit", "512M")
    }
}
