package io.hsar.mapgenerator.commandgui.save

import io.hsar.mapgenerator.commandgui.operation.OperationChangeSet
import io.hsar.mapgenerator.commandgui.operation.OperationUnitTemplate
import io.hsar.mapgenerator.commandgui.operation.OperationValueChange
import java.awt.image.BufferedImage

internal fun fixtureImage(width: Int, height: Int, argb: (x: Int, y: Int) -> Int) =
    BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB).apply {
        for (y in 0 until height) for (x in 0 until width) setRGB(x, y, argb(x, y))
    }

internal fun templateChange(before: OperationUnitTemplate? = null, after: OperationUnitTemplate? = null) =
    OperationChangeSet(unitTemplates = listOf(OperationValueChange(before, after)))
