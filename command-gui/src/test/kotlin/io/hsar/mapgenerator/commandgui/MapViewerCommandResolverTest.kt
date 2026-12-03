package io.hsar.mapgenerator.commandgui

import io.hsar.mapgenerator.commandgui.operation.OperationContent
import io.hsar.mapgenerator.commandgui.operation.OperationObjectId
import io.hsar.mapgenerator.commandgui.operation.OperationUnit
import io.hsar.mapgenerator.commandgui.operation.OperationUnitTemplateId
import io.hsar.mapgenerator.commandgui.operation.OperationGraphic
import io.hsar.mapgenerator.commandgui.operation.OperationGraphicTemplateId
import io.hsar.mapgenerator.commandgui.operation.OperationDrawingObject
import io.hsar.mapgenerator.commandgui.operation.OperationLineDrawing
import io.hsar.mapgenerator.commandgui.operation.OperationDrawingPoint
import io.hsar.mapgenerator.commandgui.operation.OperationArgb
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.equalTo
import org.junit.jupiter.api.Test
import java.util.UUID

class MapViewerCommandResolverTest {
    private val first = unit(1)
    private val second = unit(2)

    @Test
    fun `multi selection exposes only immediate group deletion`() {
        val items = MapViewerCommandResolver.contextMenu(
            first.id,
            MapViewerCommandContext(OperationContent(objects = listOf(first, second)), setOf(first.id, second.id), readOnly = false, olympiadDawnEnabled = true),
        )

        assertThat(items.map(MapViewerCommandItem::label), equalTo(listOf("Delete Selected")))
        assertThat(items.single().destructive, equalTo(true))
        assertThat(items.single().command, equalTo(MapViewerCommand.DeleteObjects(setOf(first.id, second.id))))
    }

    @Test
    fun `historical unit menu keeps inspection and explains disabled mutations`() {
        val items = MapViewerCommandResolver.contextMenu(
            first.id,
            MapViewerCommandContext(OperationContent(objects = listOf(first)), setOf(first.id), readOnly = true, olympiadDawnEnabled = false),
        )

        assertThat(items.first { it.label == "Edit Unit" }.enabled, equalTo(true))
        assertThat(items.first { it.label == "Delete Unit" }.enabled, equalTo(false))
        assertThat(items.first { it.label == "Delete Unit" }.disabledReason, equalTo("History preview is read-only."))
    }

    @Test
    fun `feature flag exposes separate report tactical and status rows`() {
        val enabled = MapViewerCommandResolver.contextMenu(
            first.id,
            MapViewerCommandContext(OperationContent(objects = listOf(first)), setOf(first.id), readOnly = false, olympiadDawnEnabled = true),
        ).map(MapViewerCommandItem::label)
        val disabled = MapViewerCommandResolver.contextMenu(
            first.id,
            MapViewerCommandContext(OperationContent(objects = listOf(first)), setOf(first.id), readOnly = false, olympiadDawnEnabled = false),
        ).map(MapViewerCommandItem::label)

        assertThat(enabled.containsAll(listOf("SCIREP", "NAVREP", "TACTICAL", "STATUS")), equalTo(true))
        assertThat(disabled.any { it in setOf("SCIREP", "NAVREP", "TACTICAL", "STATUS") }, equalTo(false))
    }

    @Test
    fun `representative context journeys expose every object action family`() {
        // Arrange
        val graphic = OperationGraphic(OperationObjectId(UUID(0, 3)), OperationGraphicTemplateId(UUID(1, 3)), "Graphic", MapCoordinate(.4, .4), .1, .1)
        val drawing = OperationDrawingObject(
            OperationObjectId(UUID(0, 4)),
            OperationLineDrawing(OperationDrawingPoint(.1, .1), OperationDrawingPoint(.2, .2), OperationArgb.of(255, 255, 0, 0)),
        )
        val content = OperationContent(objects = listOf(first, graphic, drawing))
        val context = MapViewerCommandContext(content, emptySet(), readOnly = false, olympiadDawnEnabled = true)

        // Act
        val actions = listOf(first.id, graphic.id, drawing.id)
            .flatMap { MapViewerCommandResolver.contextMenu(it, context) }
            .mapNotNull(MapViewerCommandItem::command)
            .filterIsInstance<MapViewerCommand.ObjectAction>()
            .mapTo(linkedSetOf(), MapViewerCommand.ObjectAction::action)

        // Assert
        assertThat(actions, equalTo(MapViewerObjectCommand.entries.toSet()))
    }

    @Test
    fun `parity inventory covers every viewer command family`() {
        // Arrange
        val commands = listOf(
            MapViewerCommand.TogglePanel(MapViewerPanel.GAME), MapViewerCommand.Save, MapViewerCommand.Undo, MapViewerCommand.Redo,
            MapViewerCommand.ReturnToLaunchpad, MapViewerCommand.Exit, MapViewerCommand.CloseEscapeMenu,
            MapViewerCommand.SetWorkspaceMode(MapViewerWorkspaceMode.DOCKED),
            MapViewerCommand.SetDestroyedUnitDisplayMode(io.hsar.mapgenerator.commandgui.operation.OperationDestroyedUnitDisplayMode.Full),
            MapViewerCommand.SetUnitIconSize(32.0),
            MapViewerCommand.SetFireArcDisplayMode(io.hsar.mapgenerator.commandgui.operation.OperationFireArcDisplayMode.None),
            MapViewerCommand.DeleteObjects(setOf(first.id)),
            MapViewerCommand.ObjectAction(first.id, MapViewerObjectCommand.EDIT_UNIT),
            MapViewerCommand.OpenNote(io.hsar.mapgenerator.commandgui.operation.OperationNoteId(UUID(0, 5))),
        )

        // Act / Assert
        assertThat(commands.map(::parityFamily).toSet().size, equalTo(commands.size))
    }

    private fun parityFamily(command: MapViewerCommand): String = when (command) {
        is MapViewerCommand.TogglePanel -> "toggle-panel"
        MapViewerCommand.Save -> "save"
        MapViewerCommand.Undo -> "undo"
        MapViewerCommand.Redo -> "redo"
        MapViewerCommand.ReturnToLaunchpad -> "return"
        MapViewerCommand.Exit -> "exit"
        MapViewerCommand.CloseEscapeMenu -> "close-escape"
        is MapViewerCommand.SetWorkspaceMode -> "workspace-mode"
        is MapViewerCommand.SetDestroyedUnitDisplayMode -> "destroyed-units"
        is MapViewerCommand.SetUnitIconSize -> "unit-icon-size"
        is MapViewerCommand.SetFireArcDisplayMode -> "fire-arcs"
        is MapViewerCommand.DeleteObjects -> "delete-objects"
        is MapViewerCommand.ObjectAction -> "object-action"
        is MapViewerCommand.OpenNote -> "open-note"
    }

    private fun unit(seed: Int) = OperationUnit(
        OperationObjectId(UUID(0, seed.toLong())), OperationUnitTemplateId(UUID(1, seed.toLong())), "Unit $seed", false, 0,
        MapCoordinate(0.5, 0.5), 0.05, 0.05,
    )
}
