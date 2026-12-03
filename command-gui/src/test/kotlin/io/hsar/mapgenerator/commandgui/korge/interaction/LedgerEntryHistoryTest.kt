package io.hsar.mapgenerator.commandgui.korge.interaction

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.NullNode
import com.fasterxml.jackson.databind.node.TextNode
import korlibs.image.bitmap.Bitmap32
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.equalTo
import org.junit.jupiter.api.Test
import java.util.*

class LedgerEntryHistoryTest {

    @Test
    fun `record enables undo and clears redo`() {
        val history = MapActionHistory()

        history.record(TestLedgerEntry("first"))
        history.record(TestLedgerEntry("second"))

        assertThat(history.canUndo, equalTo(true))
        assertThat(history.canRedo, equalTo(false))
    }

    @Test
    fun `recording after undo clears redo`() {
        val history = MapActionHistory()
        val controller = TestLedgerController()

        history.record(TestLedgerEntry("first"))
        history.undo(controller)
        assertThat(history.canRedo, equalTo(true))
        history.record(TestLedgerEntry("second"))

        assertThat(history.canRedo, equalTo(false))
    }

    @Test
    fun `unit template create and delete participate in undo and redo`() {
        val history = MapActionHistory()
        val controller = TestLedgerController()
        val snapshot = UnitTemplateSnapshot(
            id = UnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000001")),
            template = MapViewerUnitTemplate(
                id = UnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000001")),
                name = "Unit 1",
                bitmap = Bitmap32(4, 4),
            ),
            index = 0,
        )

        controller.createUnitTemplate(snapshot)
        history.record(CreateUnitTemplateAction(snapshot))
        history.undo(controller)
        assertThat(controller.templates, equalTo(emptyList()))

        history.redo(controller)
        assertThat(controller.templates.map { it.template.name }, equalTo(listOf("Unit 1")))

        controller.deleteUnitTemplate(snapshot.id)
        history.record(DeleteUnitTemplateAction(snapshot))
        history.undo(controller)
        assertThat(controller.templates.map { it.template.name }, equalTo(listOf("Unit 1")))
    }

    @Test
    fun `unit template edits participate in undo and redo`() {
        val history = MapActionHistory()
        val controller = TestLedgerController()
        val before = UnitTemplateSnapshot(
            id = UnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000010")),
            template = MapViewerUnitTemplate(
                id = UnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000010")),
                name = "SP",
                bitmap = Bitmap32(4, 4),
            ),
            index = 0,
        )
        val after = before.copy(
            template = before.template.copy(name = "S"),
        )

        controller.createUnitTemplate(before)
        history.record(
            EditUnitTemplateAction(
                id = before.id,
                forward = mapOf("name" to TextNode("S")),
                backward = mapOf("name" to TextNode("SP")),
                beforeSnapshot = before,
                afterSnapshot = after,
            ),
        )

        history.undo(controller)
        assertThat(controller.templates.single().template.name, equalTo("SP"))

        history.redo(controller)
        assertThat(controller.templates.single().template.name, equalTo("S"))
    }

    @Test
    fun `unit template edits can clear affiliation through the ledger`() {
        val history = MapActionHistory()
        val controller = TestLedgerController()
        val before = UnitTemplateSnapshot(
            id = UnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000011")),
            template = MapViewerUnitTemplate(
                id = UnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000011")),
                name = "SP",
                bitmap = Bitmap32(4, 4),
                affiliation = UnitAffiliation.Friend,
            ),
            index = 0,
        )

        controller.createUnitTemplate(before)
        history.record(
            EditUnitTemplateAction(
                id = before.id,
                forward = mapOf("affiliation" to NullNode.instance),
                backward = mapOf("affiliation" to TextNode("Friend")),
            ),
        )

        history.undo(controller)
        assertThat(controller.templates.single().template.affiliation, equalTo(UnitAffiliation.Friend))

        history.redo(controller)
        assertThat(controller.templates.single().template.affiliation == null, equalTo(true))
    }

    @Test
    fun `notes participate in undo and redo`() {
        val history = MapActionHistory()
        val controller = TestLedgerController()
        val note = MapNoteSnapshot(
            id = MapNoteId(UUID.fromString("00000000-0000-0000-0000-000000000101")),
            title = "Contact",
            body = "Initial body",
            referencedObjectIds = listOf(MapPlacedObjectId(UUID.fromString("00000000-0000-0000-0000-000000000201"))),
        )
        val updated = note.copy(
            title = "Contact moved",
            body = "Updated body",
            referencedObjectIds = note.referencedObjectIds + MapPlacedObjectId(UUID.fromString("00000000-0000-0000-0000-000000000202")),
        )

        controller.createNote(note)
        history.record(CreateNoteAction(note))
        history.record(EditNoteAction(note.id, MapNotePatch.diff(note, updated), MapNotePatch.diff(updated, note)))
        controller.applyNoteEdit(note.id, MapNotePatch.diff(note, updated))

        history.undo(controller)
        assertThat(controller.notes.single(), equalTo(note))

        history.redo(controller)
        assertThat(controller.notes.single(), equalTo(updated))

        controller.deleteNote(note.id)
        history.record(DeleteNoteAction(updated))
        history.undo(controller)
        assertThat(controller.notes.single(), equalTo(updated))
    }

    @Test
    fun `reverting to a turn marker restores notes to that ledger state`() {
        val history = MapActionHistory()
        val controller = TestLedgerController()
        val note = MapNoteSnapshot(
            id = MapNoteId(UUID.fromString("00000000-0000-0000-0000-000000000111")),
            title = "Before",
            body = "",
        )
        val updated = note.copy(title = "After")

        controller.createNote(note)
        history.record(CreateNoteAction(note))
        history.record(AddTurnLedgerEntry("Turn 1"))
        controller.applyNoteEdit(note.id, MapNotePatch.diff(note, updated))
        history.record(EditNoteAction(note.id, MapNotePatch.diff(note, updated), MapNotePatch.diff(updated, note)))

        history.revertToAppliedIndex(history.turnMarkers.single().appliedIndex, controller)

        assertThat(controller.notes.single(), equalTo(note))
    }

    @Test
    fun `undo entry returns the entry that changed state`() {
        val history = MapActionHistory()
        val controller = TestLedgerController()
        val entry = TestLedgerEntry("first")

        history.record(entry)

        val undone = history.undoEntry(controller)

        assertThat(undone, equalTo(entry))
        assertThat(history.canRedo, equalTo(true))
    }

    @Test
    fun `ledger entries describe the change for undo feedback`() {
        val note = MapNoteSnapshot(
            id = MapNoteId(UUID.randomUUID()),
            title = "Deployment plan",
            body = "",
        )

        assertThat(AddTurnLedgerEntry("Turn 2").changeDescription(LedgerActionDirection.Redo), equalTo("added Turn 2"))
        assertThat(CreateNoteAction(note).changeDescription(LedgerActionDirection.Undo), equalTo("removed note Deployment plan"))
        assertThat(DeleteNoteAction(note).changeDescription(LedgerActionDirection.Redo), equalTo("deleted note Deployment plan"))
        assertThat(ReorderNotesAction(emptyList(), emptyList()).changeDescription(LedgerActionDirection.Redo), equalTo("reordered notes"))
    }

    @Test
    fun objectEditDescriptionsIdentifyUnitsAndDestinationValuesWithoutUuids() {
        val id = MapPlacedObjectId(UUID.randomUUID())
        val templateId = UnitTemplateId(UUID.randomUUID())
        val before = UnitSnapshot(
            id = id,
            unitTemplateId = templateId,
            template = MapViewerUnitTemplate(templateId, "Destroyer", Bitmap32(1, 1)),
            instanceName = "Falcon",
            destroyed = false,
            facingDegrees = 45,
            mapCoordinate = MapCoordinate(0.0, 0.0),
            normalizedWidth = 1.0,
            normalizedHeight = 1.0,
            customProperties = mapOf("callsign" to "old"),
        )
        val after = before.copy(
            facingDegrees = 90,
            mapCoordinate = MapCoordinate(0.25, 0.5),
            customProperties = mapOf("callsign" to "d8f60d05-5f7d-469f-8ec5-848ea44e0ef0"),
        )
        val action = EditObjectAction.fromSnapshots(before, after)

        assertThat(
            action.changeDescription(LedgerActionDirection.Redo) { after },
            equalTo("unit Falcon (Destroyer): facing 90°, moved to (0.25, 0.5), callsign set to redacted"),
        )
        assertThat(
            action.changeDescription(LedgerActionDirection.Undo) { before },
            equalTo("unit Falcon (Destroyer): facing 45°, moved to (0, 0), callsign set to old"),
        )
        assertThat(
            BatchLedgerEntry(listOf(action, action)).changeDescription(LedgerActionDirection.Redo) { after },
            equalTo("unit Falcon (Destroyer): facing 90°, moved to (0.25, 0.5), callsign set to redacted and 1 other item"),
        )
    }

    @Test
    fun `batch ledger entries undo and redo children as one action`() {
        val history = MapActionHistory()
        val controller = TestLedgerController()
        val first = TestLedgerEntry("first")
        val second = TestLedgerEntry("second")

        history.record(BatchLedgerEntry(listOf(first, second)))
        history.undo(controller)
        history.redo(controller)

        assertThat(controller.events, equalTo(listOf("undo second", "undo first", "redo first", "redo second")))
    }

    @Test
    fun `turn markers are applied ledger entries with stable indices`() {
        val history = MapActionHistory()

        history.record(TestLedgerEntry("first"))
        history.record(AddTurnLedgerEntry("Turn 1"))
        history.record(TestLedgerEntry("second"))
        history.record(AddTurnLedgerEntry("Turn 2"))

        assertThat(
            history.turnMarkers,
            equalTo(
                listOf(
                    TurnMarker(name = "Turn 1", appliedIndex = 1),
                    TurnMarker(name = "Turn 2", appliedIndex = 3),
                ),
            ),
        )
    }

    @Test
    fun `next turn number ignores the initial operation start marker`() {
        val markers = listOf(
            TurnMarker(name = "Operation Start", appliedIndex = 0),
            TurnMarker(name = "Turn 1", appliedIndex = 2),
        )

        assertThat(markers.nextTurnNumber(), equalTo(2))
    }

    @Test
    fun `reverting to a turn marker undoes entries after that marker`() {
        val history = MapActionHistory()
        val controller = TestLedgerController()

        history.record(TestLedgerEntry("first"))
        history.record(AddTurnLedgerEntry("Turn 1"))
        history.record(TestLedgerEntry("second"))
        history.record(TestLedgerEntry("third"))

        val undone = history.revertToAppliedIndex(history.turnMarkers.single().appliedIndex, controller)

        assertThat(undone, equalTo(listOf(TestLedgerEntry("third"), TestLedgerEntry("second"))))
        assertThat(history.appliedEntries, equalTo(listOf(TestLedgerEntry("first"), AddTurnLedgerEntry("Turn 1"))))
        assertThat(history.canRedo, equalTo(true))
        assertThat(controller.events, equalTo(listOf("undo third", "undo second")))
    }

    @Test
    fun `full timeline entries include redo entries in replay order`() {
        val history = MapActionHistory()
        val controller = TestLedgerController()
        val first = TestLedgerEntry("first")
        val second = TestLedgerEntry("second")
        val third = TestLedgerEntry("third")

        history.record(first)
        history.record(second)
        history.record(third)

        history.undoEntry(controller)
        history.undoEntry(controller)

        assertThat(history.appliedEntries, equalTo(listOf(first)))
        assertThat(history.redoEntriesInReplayOrder, equalTo(listOf(second, third)))
        assertThat(history.fullTimelineEntries, equalTo(listOf(first, second, third)))
        assertThat(history.fullTimelineLastEntry, equalTo(third))
    }

    @Test
    fun `restored compatibility history retains the applied cursor and redo order`() {
        // Arrange
        val history = MapActionHistory()
        val controller = TestLedgerController()
        val entries = listOf(TestLedgerEntry("first"), TestLedgerEntry("second"), TestLedgerEntry("third"))

        // Act
        history.restore(entries, appliedCount = 1)

        // Assert
        assertThat(history.appliedEntries, equalTo(entries.take(1)))
        assertThat(history.redoEntriesInReplayOrder, equalTo(entries.drop(1)))
        assertThat(history.redoEntry(controller), equalTo(entries[1]))
        assertThat(controller.events, equalTo(listOf("redo second")))
    }

    @Test
    fun `autosave advances history to the live head and empties redo entries`() {
        val history = MapActionHistory()
        val controller = TestLedgerController()
        val first = TestLedgerEntry("first")
        val second = TestLedgerEntry("second")
        val third = TestLedgerEntry("third")
        listOf(first, second, third).forEach(history::record)
        history.undoEntry(controller)
        history.undoEntry(controller)
        controller.events.clear()

        val reapplied = history.advanceToLiveHeadForAutosave(controller)

        assertThat(reapplied, equalTo(listOf(second, third)))
        assertThat(history.appliedEntries, equalTo(listOf(first, second, third)))
        assertThat(history.canRedo, equalTo(false))
        assertThat(controller.events, equalTo(listOf("redo second", "redo third")))
    }

    @Test
    fun `edit mode injects an active current row when the current ledger does not end with a turn`() {
        val history = MapActionHistory()
        history.record(TestLedgerEntry("first"))
        history.record(AddTurnLedgerEntry("Turn 1"))
        history.record(TestLedgerEntry("second"))

        val state = history.turnPanelState(TurnPanelMode.Edit)

        assertThat(state.rows.map { it.label }, equalTo(listOf("Turn 1", "Current")))
        assertThat(state.rows.map { it.active }, equalTo(listOf(false, true)))
    }

    @Test
    fun `edit mode marks the final turn active when the current ledger ends with a turn`() {
        val history = MapActionHistory()
        history.record(TestLedgerEntry("first"))
        history.record(AddTurnLedgerEntry("Turn 1"))
        history.record(TestLedgerEntry("second"))
        history.record(AddTurnLedgerEntry("Turn 2"))

        val state = history.turnPanelState(TurnPanelMode.Edit)

        assertThat(state.rows.map { it.label }, equalTo(listOf("Turn 1", "Turn 2")))
        assertThat(state.rows.map { it.active }, equalTo(listOf(false, true)))
    }

    @Test
    fun `edit mode after undo marks the last applied turn active even with redo entries`() {
        val history = MapActionHistory()
        val controller = TestLedgerController()

        history.record(AddTurnLedgerEntry("Operation Start"))
        history.record(TestLedgerEntry("first"))
        history.record(AddTurnLedgerEntry("Turn 1"))
        history.record(TestLedgerEntry("second"))

        history.undoEntry(controller)

        val state = history.turnPanelState(TurnPanelMode.Edit)

        assertThat(state.rows.map { it.label }, equalTo(listOf("Operation Start", "Turn 1")))
        assertThat(state.rows.map { it.active }, equalTo(listOf(false, true)))
    }

    @Test
    fun `read only mode keeps current visible when the full timeline does not end with a turn`() {
        val history = MapActionHistory()
        val controller = TestLedgerController()

        history.record(TestLedgerEntry("first"))
        history.record(AddTurnLedgerEntry("Turn 1"))
        history.record(TestLedgerEntry("second"))
        history.record(TestLedgerEntry("third"))

        val selectedTurn = history.turnMarkers.single()
        history.revertToAppliedIndex(selectedTurn.appliedIndex, controller)
        val state = history.turnPanelState(TurnPanelMode.ReadOnly(selectedTurn.appliedIndex))

        assertThat(state.rows.map { it.label }, equalTo(listOf("Turn 1", "Current")))
        assertThat(state.rows.map { it.active }, equalTo(listOf(true, false)))
    }

    @Test
    fun `read only mode does not inject current when the full timeline ends with a turn`() {
        val history = MapActionHistory()
        val controller = TestLedgerController()

        history.record(AddTurnLedgerEntry("Operation Start"))
        history.record(AddTurnLedgerEntry("Turn 1"))

        history.revertToAppliedIndex(0, controller)
        val state = history.turnPanelState(TurnPanelMode.ReadOnly(0))

        assertThat(state.rows.map { it.label }, equalTo(listOf("Operation Start", "Turn 1")))
        assertThat(state.rows.map { it.active }, equalTo(listOf(true, false)))
    }

    private val TurnPanelRow.label: String
        get() = when (this) {
            is TurnPanelRow.Current -> "Current"
            is TurnPanelRow.Marker -> marker.name
        }

    private data class TestLedgerEntry(
        val name: String,
    ) : LedgerEntry {
        override fun undo(controller: LedgerController) {
            (controller as? TestLedgerController)?.events?.add("undo $name")
        }

        override fun redo(controller: LedgerController) {
            (controller as? TestLedgerController)?.events?.add("redo $name")
        }
    }

    private class TestLedgerController : LedgerController {
        val templates = mutableListOf<UnitTemplateSnapshot>()
        val notes = mutableListOf<MapNoteSnapshot>()
        val events = mutableListOf<String>()

        override fun createObject(snapshot: MapPlacedObjectSnapshot) = Unit

        override fun applyObjectEdit(id: MapPlacedObjectId, changes: Map<String, JsonNode?>) = Unit

        override fun deleteObject(id: MapPlacedObjectId): MapPlacedObjectSnapshot? = null

        override fun createUnitTemplate(snapshot: UnitTemplateSnapshot) {
            val insertionIndex = snapshot.index.coerceIn(0, templates.size)
            templates.add(insertionIndex, snapshot)
        }

        override fun deleteUnitTemplate(id: UnitTemplateId): UnitTemplateSnapshot? {
            val index = templates.indexOfFirst { it.id == id }
            if (index < 0) return null
            return templates.removeAt(index)
        }

        override fun replaceUnitTemplate(snapshot: UnitTemplateSnapshot) {
            val index = templates.indexOfFirst { it.id == snapshot.id }
            if (index >= 0) {
                templates[index] = snapshot
            }
        }

        override fun applyUnitTemplateEdit(id: UnitTemplateId, changes: Map<String, JsonNode?>): UnitTemplateSnapshot? {
            val index = templates.indexOfFirst { it.id == id }
            if (index < 0) return null
            val updated = MapViewerUnitTemplatePatch.apply(templates[index], changes)
            templates[index] = updated
            return updated
        }

        override fun createNote(snapshot: MapNoteSnapshot) {
            notes.removeAll { it.id == snapshot.id }
            notes += snapshot
        }

        override fun applyNoteEdit(id: MapNoteId, changes: Map<String, JsonNode?>): MapNoteSnapshot? {
            val index = notes.indexOfFirst { it.id == id }
            if (index < 0) return null
            val updated = MapNotePatch.apply(notes[index], changes)
            notes[index] = updated
            return updated
        }

        override fun deleteNote(id: MapNoteId): MapNoteSnapshot? {
            val index = notes.indexOfFirst { it.id == id }
            if (index < 0) return null
            return notes.removeAt(index)
        }
    }
}
