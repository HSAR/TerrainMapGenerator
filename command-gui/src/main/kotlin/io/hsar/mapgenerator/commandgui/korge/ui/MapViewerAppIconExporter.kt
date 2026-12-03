package io.hsar.mapgenerator.commandgui.korge.ui

import io.hsar.mapgenerator.commandgui.MapViewerAppIconExporter as NeutralIconExporter
import io.hsar.mapgenerator.commandgui.korge.adapter.toKorgeBitmap
import java.nio.file.Path

/** Compatibility API for callers of the KorGE icon exporter. */
object MapViewerAppIconExporter {
    const val DEFAULT_SIZE = NeutralIconExporter.DEFAULT_SIZE

    fun export(target: Path, size: Int = DEFAULT_SIZE) = NeutralIconExporter.export(target, size)

    fun render(size: Int = DEFAULT_SIZE) = NeutralIconExporter.renderImage(size).toKorgeBitmap().premultipliedIfRequired()
}
