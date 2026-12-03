package io.hsar.mapgenerator.commandgui.save

import io.hsar.mapgenerator.commandgui.AssetSource
import io.hsar.mapgenerator.commandgui.MapCoordinate
import io.hsar.mapgenerator.commandgui.MapViewerLedgerEntryKind
import io.hsar.mapgenerator.commandgui.MapViewerSavedCamera
import io.hsar.mapgenerator.commandgui.MapViewerSettings
import io.hsar.mapgenerator.commandgui.nextTestUuid
import io.hsar.mapgenerator.commandgui.operation.*
import io.hsar.mapgenerator.grid.ReferenceSystem
import io.hsar.mapgenerator.image.Palette
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.equalTo
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.awt.Color
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.util.*
import java.util.Collections.emptyList
import java.util.Collections.emptyMap
import java.util.Collections.emptySet
import java.util.zip.ZipFile
import javax.imageio.ImageIO

class OperationSaveRoundTripTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `save load and save again preserves the operation shape`() {
        val operationId = UUID.fromString("00000000-0000-0000-0000-0000000000cc")
        val additionalData = """{"note":"keep-me"}""".toByteArray()
        val mapFile = tempDir.resolve("map.png")
        val mapImage = BufferedImage(960, 540, BufferedImage.TYPE_INT_RGB)
        ImageIO.write(mapImage, "png", mapFile.toFile())
        val unitFile = tempDir.resolve("unit.svg")
        Files.writeString(
            unitFile,
            """<svg xmlns="http://www.w3.org/2000/svg" width="8" height="8"><rect x="0" y="0" width="8" height="8" fill="red"/></svg>""",
        )

        val unitBitmap = fixtureImage(8, 8) { _, _ -> Color.RED.rgb }
        val unitTemplate = OperationUnitTemplate(
            id = OperationUnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000001")),
            name = "Alpha",
            image = unitBitmap,
            index = 0,
            assetSource = AssetSource.fromFile(unitFile.toFile()),
            affiliation = OperationUnitAffiliation.NEUTRAL,
        )
        val createdUnit = OperationUnit(
            id = OperationObjectId(UUID.fromString("00000000-0000-0000-0000-000000000007")),
            unitTemplateId = unitTemplate.id,
            affiliation = unitTemplate.affiliation,
            instanceName = "Alpha 1",
            destroyed = false,
            facingDegrees = null,
            coordinate = MapCoordinate(0.25, 0.75),
            normalizedWidth = 0.08,
            normalizedHeight = 0.08,
        )
        val movedUnit = createdUnit.copy(
            instanceName = "Alpha 2",
            destroyed = true,
            facingDegrees = 135,
            coordinate = MapCoordinate(0.5, 0.4),
        )
        val createdDrawing = OperationDrawingObject(
            id = OperationObjectId(UUID.fromString("00000000-0000-0000-0000-000000000009")),
            drawing = OperationOvalDrawing(
                centre = OperationDrawingPoint(0.3, 0.4),
                xRadius = 0.2,
                yRadius = 0.2,
                rotationDegrees = 25.0,
                colour = OperationArgb(Color.RED.rgb),
            ),
            customProperties = mapOf("displayName" to "Survey zone"),
        )
        val createdNote = OperationNote(
            id = OperationNoteId(UUID.fromString("00000000-0000-0000-0000-0000000000a1")),
            title = "Contact",
            body = "Initial note body",
            referencedObjectIds = listOf(createdUnit.id, createdDrawing.id),
        )
        val editedNote = createdNote.copy(
            title = "Contact moved",
            body = "Updated note body",
            referencedObjectIds = listOf(createdUnit.id),
        )
        val ledger = listOf(
            templateChange(after = unitTemplate),
            objectChange(after = createdUnit),
            objectChange(createdUnit, movedUnit),
            objectChange(after = createdDrawing),
            objectChange(before = createdDrawing),
            noteChange(after = createdNote),
            noteChange(createdNote, editedNote),
            noteChange(before = editedNote),
        )

        val writer = OperationSaveWriter(uuidGenerator = ::nextTestUuid)
        val firstSave = writer.write(
            request(
                operationId = operationId,
                mapImage = mapImage,
                mapSource = AssetSource.fromFile(mapFile.toFile()),
                timeline = ledger.toTimeline(),
                additionalDataJson = additionalData,
            ),
            tempDir.resolve("first.oct.zip"),
        )

        val loaded = OperationSaveLoader().load(firstSave)
        assertThat(
            loaded.timeline.contentAt().unitTemplates.single().affiliation,
            equalTo(OperationUnitAffiliation.NEUTRAL),
        )
        assertThat(
            loaded.timeline.contentAt().objects.single(),
            equalTo(movedUnit.copy(affiliation = OperationUnitAffiliation.NEUTRAL)),
        )
        val secondSave = writer.write(
            request(
                operationId = loaded.operationId,
                operationName = loaded.operationName,
                createdAt = loaded.createdAt,
                updatedAt = loaded.updatedAt,
                camera = loaded.camera ?: MapViewerSavedCamera(0.5, 0.5, 1.0),
                settings = loaded.settings,
                mapImage = loaded.mapImage,
                mapSource = null,
                timeline = loaded.timeline,
                additionalDataJson = loaded.additionalDataJson,
            ),
            tempDir.resolve("second.oct.zip"),
        )

        val reread = OperationSaveReader().read(secondSave)
        assertThat(reread.game.id, equalTo(operationId.toString()))
        assertThat(reread.game.name, equalTo("Round Trip"))
        assertThat(reread.game.map.unitsPerPixel, equalTo(20.0))
        assertThat(reread.game.map.referenceSystem, equalTo(ReferenceSystem.MGRS))
        assertThat(reread.game.map.assetId.isNotBlank(), equalTo(true))
        assertThat(reread.game.map.mapId.isNullOrBlank(), equalTo(false))
        assertThat(reread.game.map.gridStartX != null, equalTo(true))
        assertThat(reread.game.map.gridStartY != null, equalTo(true))
        assertThat(reread.ledger.entries.size, equalTo(8))
        assertThat(
            reread.ledger.entries.map { it::class.simpleName },
            equalTo(
                listOf(
                    "CreateUnitTemplateEntrySaveDto", "CreateObjectEntrySaveDto", "EditObjectEntrySaveDto",
                    "CreateObjectEntrySaveDto", "DeleteObjectEntrySaveDto", "CreateNoteEntrySaveDto",
                    "EditNoteEntrySaveDto", "DeleteNoteEntrySaveDto",
                )
            ),
        )
        assertThat(reread.ledger.entries[2] is EditObjectEntrySaveDto, equalTo(true))
        assertThat((reread.ledger.entries[2] as EditObjectEntrySaveDto).forward["facingDegrees"]?.asInt(), equalTo(135))
        assertThat(reread.ledger.entries[5] is CreateNoteEntrySaveDto, equalTo(true))
        val savedNote = (reread.ledger.entries[5] as CreateNoteEntrySaveDto).note
        assertThat(savedNote.title, equalTo("Contact"))
        assertThat(savedNote.body, equalTo("Initial note body"))
        assertThat(savedNote.referencedObjectIds, equalTo(listOf(createdUnit.id.value, createdDrawing.id.value)))
        assertThat((reread.ledger.entries[6] as EditNoteEntrySaveDto).forward["title"]?.asText(), equalTo("Contact moved"))

        ZipFile(secondSave.toFile()).use { zip ->
            assertThat(zip.getEntry("assets/$operationId.jpg") != null, equalTo(true))
            assertThat(zip.read("additionalData.json").contentEquals(additionalData), equalTo(true))
            assertThat(
                zip.entries().asSequence().any { entry ->
                    !entry.isDirectory && entry.name.startsWith("assets/") && entry.name.endsWith(".svg")
                },
                equalTo(true),
            )
        }
    }

    @Test
    fun `png unit icons keep their colours across repeated save loads`() {
        val operationId = UUID.fromString("00000000-0000-0000-0000-0000000000cd")
        val iconSource = AssetSource(
            path = tempDir.resolve("missing-icon.png").toString(),
            originalFilename = "missing-icon.png",
            extension = "png",
            mediaType = "image/png",
        )
        val template = OperationUnitTemplate(
            id = OperationUnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000011")),
            name = "Alpha",
            image = fixtureImage(2, 1) { x, _ ->
                if (x == 0) Color.RED.rgb else Color.BLUE.rgb
            },
            index = 0,
            assetSource = iconSource,
        )

        val firstSave = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = operationId,
                mapImage = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB),
                mapSource = null,
                timeline = listOf(templateChange(after = template)).toTimeline(),
            ),
            tempDir.resolve("first-icon-save.oct.zip"),
        )

        val firstLoaded = OperationSaveLoader().load(firstSave)
        val firstTemplate = firstLoaded.timeline.contentAt().unitTemplates.single()
        assertThat(firstTemplate.image.getRGB(0, 0), equalTo(Color.RED.rgb))
        assertThat(firstTemplate.image.getRGB(1, 0), equalTo(Color.BLUE.rgb))

        val secondSave = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = firstLoaded.operationId,
                operationName = firstLoaded.operationName,
                createdAt = firstLoaded.createdAt,
                updatedAt = firstLoaded.updatedAt,
                camera = firstLoaded.camera ?: MapViewerSavedCamera(0.5, 0.5, 1.0),
                settings = firstLoaded.settings,
                mapImage = firstLoaded.mapImage,
                mapSource = null,
                timeline = firstLoaded.timeline,
            ),
            tempDir.resolve("second-icon-save.oct.zip"),
        )

        val secondLoaded = OperationSaveLoader().load(secondSave)
        val secondTemplate = secondLoaded.timeline.contentAt().unitTemplates.single()
        assertThat(secondTemplate.image.getRGB(0, 0), equalTo(Color.RED.rgb))
        assertThat(secondTemplate.image.getRGB(1, 0), equalTo(Color.BLUE.rgb))
    }

    @Test
    fun `unit and unit template custom properties save load and save again as flat fields`() {
        val operationId = UUID.fromString("00000000-0000-0000-0000-0000000000d4")
        val template = OperationUnitTemplate(
            id = OperationUnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000030")),
            name = "Recon",
            image = fixtureImage(4, 4) { _, _ -> Color.GREEN.rgb },
            index = 0,
            customProperties = mapOf("role" to "screen", "echelon" to "platoon"),
        )
        val unit = OperationUnit(
            id = OperationObjectId(UUID.fromString("00000000-0000-0000-0000-000000000031")),
            unitTemplateId = template.id,
            affiliation = template.affiliation,
            instanceName = "Recon 1",
            destroyed = false,
            facingDegrees = null,
            coordinate = MapCoordinate(0.25, 0.75),
            normalizedWidth = 0.08,
            normalizedHeight = 0.08,
            customProperties = mapOf("callsign" to "R1", "morale" to "steady"),
        )

        val firstSave = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = operationId,
                mapImage = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB),
                mapSource = null,
                timeline = listOf(
                    templateChange(after = template),
                    objectChange(after = unit),
                ).toTimeline(),
            ),
            tempDir.resolve("custom-properties-first.oct.zip"),
        )

        assertFlatCustomProperties(firstSave)
        val loaded = OperationSaveLoader().load(firstSave)
        assertThat(
            loaded.timeline.contentAt().unitTemplates.single().customProperties,
            equalTo(template.customProperties),
        )
        assertThat(
            (loaded.timeline.contentAt().objects.single() as OperationUnit).customProperties,
            equalTo(unit.customProperties),
        )

        val secondSave = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = loaded.operationId,
                operationName = loaded.operationName,
                mapImage = loaded.mapImage,
                mapSource = loaded.mapAssetSource,
                timeline = loaded.timeline,
            ),
            tempDir.resolve("custom-properties-second.oct.zip"),
        )

        assertFlatCustomProperties(secondSave)
    }

    @Test
    fun `unit affiliation saves and loads through the save file`() {
        val operationId = UUID.fromString("00000000-0000-0000-0000-0000000000d5")
        val template = OperationUnitTemplate(
            id = OperationUnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000033")),
            name = "Recon",
            image = fixtureImage(4, 4) { _, _ -> Color.GREEN.rgb },
            index = 0,
            affiliation = OperationUnitAffiliation.FRIEND,
        )
        val unit = OperationUnit(
            id = OperationObjectId(UUID.fromString("00000000-0000-0000-0000-000000000034")),
            unitTemplateId = template.id,
            affiliation = OperationUnitAffiliation.HOSTILE,
            instanceName = "Recon 1",
            destroyed = false,
            facingDegrees = null,
            coordinate = MapCoordinate(0.25, 0.75),
            normalizedWidth = 0.08,
            normalizedHeight = 0.08,
        )

        val savePath = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = operationId,
                mapImage = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB),
                mapSource = null,
                timeline = listOf(
                    templateChange(after = template),
                    objectChange(after = unit),
                ).toTimeline(),
            ),
            tempDir.resolve("unit-affiliation-save.oct.zip"),
        )

        val loaded = OperationSaveLoader().load(savePath)
        val loadedUnit = (loaded.timeline.contentAt().objects.single() as OperationUnit)

        assertThat(loadedUnit.affiliation, equalTo(OperationUnitAffiliation.HOSTILE))
    }

    @Test
    fun `unit affiliation edits in ledger replay to the latest affiliation after load`() {
        val operationId = UUID.fromString("00000000-0000-0000-0000-0000000000d6")
        val template = OperationUnitTemplate(
            id = OperationUnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000035")),
            name = "Recon",
            image = fixtureImage(4, 4) { _, _ -> Color.GREEN.rgb },
            index = 0,
            affiliation = OperationUnitAffiliation.FRIEND,
        )
        val created = OperationUnit(
            id = OperationObjectId(UUID.fromString("00000000-0000-0000-0000-000000000036")),
            unitTemplateId = template.id,
            affiliation = template.affiliation,
            instanceName = "Recon 1",
            destroyed = false,
            facingDegrees = null,
            coordinate = MapCoordinate(0.25, 0.75),
            normalizedWidth = 0.08,
            normalizedHeight = 0.08,
        )
        val edited = created.copy(affiliation = OperationUnitAffiliation.HOSTILE)

        val savePath = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = operationId,
                mapImage = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB),
                mapSource = null,
                timeline = listOf(
                    templateChange(after = template),
                    objectChange(after = created),
                    objectChange(created, edited),
                ).toTimeline(),
            ),
            tempDir.resolve("unit-affiliation-edit-save.oct.zip"),
        )

        val loaded = OperationSaveLoader().load(savePath)
        val replayedUnit = loaded.timeline.contentAt().objects.single() as OperationUnit

        assertThat(replayedUnit.affiliation, equalTo(OperationUnitAffiliation.HOSTILE))
        assertThat(
            loaded.timeline.entries.last().changeSet.objects.single().after,
            equalTo(edited),
        )
    }

    @Test
    fun `unknown non-string unit and unit template properties load as compact json strings`() {
        val unit = OperationSaveJson.objectMapper.readValue(
            """
            {
              "type": "unit",
              "unitTemplateId": "00000000-0000-0000-0000-000000000030",
              "instanceName": "Recon 1",
              "destroyed": false,
              "facingDegrees": null,
              "affiliation": "Friend",
              "mapCoordinate": { "x": 0.25, "y": 0.75 },
              "normalizedWidth": 0.08,
              "normalizedHeight": 0.08,
              "priority": 3,
              "flags": ["fast", true],
              "metadata": { "supply": 2 },
              "unknownNull": null
            }
            """.trimIndent(),
            SavedMapObjectDto::class.java,
        ) as SavedUnitObjectDto
        val template = OperationSaveJson.objectMapper.readValue(
            """
            {
              "name": "Recon",
              "assetId": "00000000-0000-0000-0000-000000000032",
              "affiliation": "Friend",
              "priority": 3,
              "metadata": { "supply": 2 },
              "unknownNull": null
            }
            """.trimIndent(),
            UnitTemplateSaveDto::class.java,
        )

        assertThat(
            unit.affiliation,
            equalTo(UnitAffiliationSaveDto.Friend),
        )
        assertThat(
            unit.customProperties,
            equalTo(
                mapOf(
                    "priority" to "3",
                    "flags" to """["fast",true]""",
                    "metadata" to """{"supply":2}""",
                    "unknownNull" to "null",
                ),
            ),
        )
        assertThat(
            template.customProperties,
            equalTo(
                mapOf(
                    "priority" to "3",
                    "metadata" to """{"supply":2}""",
                    "unknownNull" to "null",
                ),
            ),
        )
    }

    @Test
    fun `unit templates that share an asset still round trip with distinct names`() {
        val operationId = UUID.fromString("00000000-0000-0000-0000-0000000000ce")
        val iconSource = AssetSource(
            path = tempDir.resolve("shared-icon.png").toString(),
            originalFilename = "shared-icon.png",
            extension = "png",
            mediaType = "image/png",
        )
        val image = fixtureImage(2, 2) { _, _ -> Color.RED.rgb }
        val alpha = OperationUnitTemplate(
            id = OperationUnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000001")),
            name = "Alpha",
            image = image,
            index = 0,
            assetSource = iconSource,
        )
        val bravo = OperationUnitTemplate(
            id = OperationUnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000002")),
            name = "Bravo",
            image = image,
            index = 0,
            assetSource = iconSource,
        )

        val savePath = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = operationId,
                mapImage = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB),
                mapSource = null,
                timeline = listOf(
                    templateChange(after = alpha),
                    templateChange(after = bravo.copy(index = 1)),
                ).toTimeline(),
            ),
            tempDir.resolve("shared-icon-save.oct.zip"),
        )

        val loaded = OperationSaveLoader().load(savePath)
        val loadedNames = loaded.timeline.contentAt().unitTemplates.map { it.name }

        assertThat(loadedNames, equalTo(listOf("Alpha", "Bravo")))
        assertThat(loaded.timeline.contentAt().unitTemplates.size, equalTo(2))
    }

    @Test
    fun `distinct unit template icons stay distinct after a save load save cycle`() {
        val operationId = UUID.fromString("00000000-0000-0000-0000-0000000000cf")
        val firstSource = AssetSource(
            path = tempDir.resolve("alpha-icon.png").toString(),
            originalFilename = "alpha-icon.png",
            extension = "png",
            mediaType = "image/png",
        )
        val secondSource = AssetSource(
            path = tempDir.resolve("bravo-icon.png").toString(),
            originalFilename = "bravo-icon.png",
            extension = "png",
            mediaType = "image/png",
        )
        val alpha = OperationUnitTemplate(
            id = OperationUnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000003")),
            name = "Alpha",
            image = fixtureImage(2, 2) { x, _ -> if (x == 0) Color.RED.rgb else Color.YELLOW.rgb },
            index = 0,
            assetSource = firstSource,
        )
        val bravo = OperationUnitTemplate(
            id = OperationUnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000004")),
            name = "Bravo",
            image = fixtureImage(2, 2) { x, _ -> if (x == 0) Color.BLUE.rgb else Color.GREEN.rgb },
            index = 0,
            assetSource = secondSource,
        )

        val firstSave = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = operationId,
                mapImage = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB),
                mapSource = null,
                timeline = listOf(
                    templateChange(after = alpha),
                    templateChange(after = bravo.copy(index = 1)),
                ).toTimeline(),
            ),
            tempDir.resolve("distinct-icons-first.oct.zip"),
        )

        val loaded = OperationSaveLoader().load(firstSave)
        val secondSave = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = loaded.operationId,
                operationName = loaded.operationName,
                createdAt = loaded.createdAt,
                updatedAt = loaded.updatedAt,
                camera = loaded.camera ?: MapViewerSavedCamera(0.5, 0.5, 1.0),
                settings = loaded.settings,
                mapImage = loaded.mapImage,
                mapSource = null,
                timeline = loaded.timeline,
            ),
            tempDir.resolve("distinct-icons-second.oct.zip"),
        )

        val reread = OperationSaveReader().read(secondSave)
        val assetIds = reread.ledger.entries
            .filterIsInstance<CreateUnitTemplateEntrySaveDto>()
            .map { it.unitTemplate.template.assetId }

        assertThat(assetIds.distinct().size, equalTo(2))
    }

    @Test
    fun `edit unit template entries round trip through the save file`() {
        val operationId = UUID.fromString("00000000-0000-0000-0000-0000000000d0")
        val image = fixtureImage(4, 4) { _, _ -> Color.RED.rgb }
        val template = OperationUnitTemplate(
            id = OperationUnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000020")),
            name = "SP",
            image = image,
            index = 0,
            assetSource = AssetSource(
                path = tempDir.resolve("template.png").toString(),
                originalFilename = "template.png",
                extension = "png",
                mediaType = "image/png",
            ),
            affiliation = OperationUnitAffiliation.HOSTILE,
        )
        val before = template
        val after = before.copy(name = "S", affiliation = OperationUnitAffiliation.UNKNOWN)

        val savePath = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = operationId,
                mapImage = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB),
                mapSource = null,
                timeline = listOf(
                    templateChange(after = before),
                    templateChange(before, after),
                ).toTimeline(),
            ),
            tempDir.resolve("edit-template-save.oct.zip"),
        )

        val reread = OperationSaveReader().read(savePath)
        assertThat(reread.ledger.entries[1] is EditUnitTemplateEntrySaveDto, equalTo(true))

        val loaded = OperationSaveLoader().load(savePath)
        val edit = loaded.timeline.entries.last().changeSet.unitTemplates.single()
        assertThat(edit.before?.id, equalTo(before.id))
        assertThat(edit.after?.name, equalTo("S"))
        assertThat(edit.after?.affiliation, equalTo(OperationUnitAffiliation.UNKNOWN))
    }

    @Test
    fun `edited imported ship template unitClass override round trips through the save file`() {
        val operationId = UUID.fromString("00000000-0000-0000-0000-0000000000d6")
        val definition = io.hsar.mapgenerator.commandgui.operation.OlympiadDawnShip.parse(
            """{"hull":{"points":1,"rows":1},"armour":[],"systems":[],"mass":10,"class":"Armed Cargo Ship Freighter","name":"Cargo"}""",
        )
        val template = OperationUnitTemplate(
            id = OperationUnitTemplateId(UUID.fromString("00000000-0000-0000-0000-000000000037")),
            name = "Cargo",
            image = fixtureImage(4, 4) { _, _ -> Color.RED.rgb },
            index = 0,
            customProperties = io.hsar.mapgenerator.commandgui.operation.OlympiadDawnShip.importedTemplateProperties(emptyMap(), definition),
        )
        val before = template
        val after = before.copy(
            customProperties = OlympiadDawnShip.importedTemplateProperties(
                before.customProperties + ("unitClass" to "MV"),
                definition,
            ),
        )

        val savePath = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = operationId,
                mapImage = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB),
                mapSource = null,
                timeline = listOf(
                    templateChange(after = before),
                    templateChange(before, after),
                ).toTimeline(),
            ),
            tempDir.resolve("edit-imported-template-unit-class-save.oct.zip"),
        )

        val loaded = OperationSaveLoader().load(savePath)
        val edit = loaded.timeline.entries.last().changeSet.unitTemplates.single()
        assertThat(edit.after?.customProperties?.get("unitClass"), equalTo("MV"))
    }

    @Test
    fun `drawing colour round trips through the save file`() {
        val operationId = UUID.fromString("00000000-0000-0000-0000-0000000000d1")
        val drawing = OperationDrawingObject(
            id = OperationObjectId(UUID.fromString("00000000-0000-0000-0000-000000000021")),
            drawing = OperationOvalDrawing(
                centre = OperationDrawingPoint(0.4, 0.6),
                xRadius = 0.1,
                yRadius = 0.1,
                colour = OperationArgb(Color.BLUE.rgb),
            ),
        )

        val savePath = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = operationId,
                mapImage = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB),
                mapSource = null,
                timeline = OperationTimeline().recordChange(objectChange(after = drawing)),
            ),
            tempDir.resolve("drawing-colour-save.oct.zip"),
        )

        val loadedDrawing = OperationSaveLoader().load(savePath)
            .timeline.contentAt().objects.single() as OperationDrawingObject

        assertThat(loadedDrawing.drawing.colour, equalTo(OperationArgb(Color.BLUE.rgb)))
    }

    @Test
    fun `batch ledger entries round trip through the save file`() {
        val operationId = UUID.fromString("00000000-0000-0000-0000-0000000000d2")
        val drawing = OperationDrawingObject(
            id = OperationObjectId(UUID.fromString("00000000-0000-0000-0000-000000000022")),
            drawing = OperationOvalDrawing(
                centre = OperationDrawingPoint(0.4, 0.6),
                xRadius = 0.1,
                yRadius = 0.1,
                colour = OperationArgb(Color.RED.rgb),
            ),
        )

        val savePath = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = operationId,
                mapImage = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB),
                mapSource = null,
                timeline = OperationTimeline().recordChanges(listOf(objectChange(after = drawing), objectChange(before = drawing))),
            ),
            tempDir.resolve("batch-ledger-save.oct.zip"),
        )

        assertThat(OperationSaveReader().read(savePath).ledger.entries.single() is BatchLedgerEntrySaveDto, equalTo(true))
        val batch = OperationSaveLoader().load(savePath).timeline.entries.single()
        assertThat(batch.kind, equalTo(MapViewerLedgerEntryKind.BATCH))
        assertThat(batch.componentChangeSets, equalTo(listOf(objectChange(after = drawing), objectChange(before = drawing))))
    }

    @Test
    fun `turn marker ledger entries round trip through the save file`() {
        val thumbnailAssetId = UUID.fromString("00000000-0000-0000-0000-0000000000f3")
        val thumbnail = BufferedImage(320, 180, BufferedImage.TYPE_INT_RGB).also {
            it.setRGB(10, 10, Color.RED.rgb)
        }
        val savePath = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = UUID.fromString("00000000-0000-0000-0000-0000000000d3"),
                mapImage = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB),
                mapSource = null,
                timeline = OperationTimeline().record(OperationTimelineEntries.turn("Turn 3", thumbnailAssetId)),
                generatedImageAssets = listOf(OperationGeneratedImage(thumbnailAssetId, "turn-thumbnail", thumbnail)),
            ),
            tempDir.resolve("turn-ledger-save.oct.zip"),
        )

        val entry = OperationSaveReader().read(savePath).ledger.entries.single()
        val loaded = OperationSaveLoader().load(savePath)
        val loadedEntry = loaded.timeline.entries.single()

        assertThat(entry is AddTurnEntrySaveDto, equalTo(true))
        assertThat((entry as AddTurnEntrySaveDto).name, equalTo("Turn 3"))
        assertThat(entry.thumbnailAssetId, equalTo(thumbnailAssetId))
        assertThat(loadedEntry.turnName, equalTo("Turn 3"))
        assertThat(loadedEntry.turnThumbnailAssetId, equalTo(thumbnailAssetId))
        assertThat(loaded.generatedImageAssets.single().id, equalTo(thumbnailAssetId))
        ZipFile(savePath.toFile()).use { zip ->
            assertThat(zip.getEntry("assets/$thumbnailAssetId.jpg") != null, equalTo(true))
        }
    }

    @Test
    fun `loaded jpg map assets are saved back out as jpg`() {
        val jpgFile = tempDir.resolve("map.jpg")
        val jpgImage = BufferedImage(48, 32, BufferedImage.TYPE_INT_RGB).also {
            it.setRGB(1, 1, Color.BLUE.rgb)
        }
        ImageIO.write(jpgImage, "jpg", jpgFile.toFile())

        val firstSave = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = UUID.fromString("00000000-0000-0000-0000-0000000000f4"),
                mapImage = jpgImage,
                mapSource = AssetSource.fromFile(jpgFile.toFile()),
            ),
            tempDir.resolve("map-jpg-first.oct.zip"),
        )

        val loaded = OperationSaveLoader().load(firstSave)
        val secondSave = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = loaded.operationId,
                operationName = loaded.operationName,
                mapImage = loaded.mapImage,
                mapSource = loaded.mapAssetSource,
                timeline = loaded.timeline,
            ),
            tempDir.resolve("map-jpg-second.oct.zip"),
        )

        val reread = OperationSaveReader().read(secondSave)
        ZipFile(secondSave.toFile()).use { zip ->
            assertThat(zip.getEntry("assets/${reread.game.map.assetId}.jpg") != null, equalTo(true))
            assertThat(zip.getEntry("assets/${reread.game.map.assetId}.png") == null, equalTo(true))
        }
    }

    @Test
    fun `grid colour saves as map hex value and loads into settings`() {
        val savePath = OperationSaveWriter(uuidGenerator = ::nextTestUuid).write(
            request(
                operationId = UUID.fromString("00000000-0000-0000-0000-0000000000f5"),
                mapImage = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB),
                mapSource = null,
                settings = MapViewerSettings(
                    operationName = "Grid Colour",
                    availableLayers = emptyList(),
                    enabledLayerIds = emptySet(),
                    staticLayerImages = emptyMap(),
                    width = 64,
                    height = 64,
                    unitsPerPixel = 20.0,
                    gridColour = Palette.Colours.DARK,
                ),
            ),
            tempDir.resolve("grid-colour-save.oct.zip"),
        )

        val reread = OperationSaveReader().read(savePath)
        val loaded = OperationSaveLoader().load(savePath)

        assertThat(reread.game.map.gridColour, equalTo("#120909"))
        assertThat(loaded.settings.gridColour, equalTo(Palette.Colours.DARK))
    }

    private fun request(
        operationId: UUID,
        operationName: String = "Round Trip",
        createdAt: Instant = Instant.parse("2026-06-19T10:00:00Z"),
        updatedAt: Instant = Instant.parse("2026-06-19T10:10:00Z"),
        camera: MapViewerSavedCamera = MapViewerSavedCamera(0.5, 0.5, 1.5),
        settings: MapViewerSettings = MapViewerSettings(
            operationName = operationName,
            availableLayers = emptyList(),
            enabledLayerIds = emptySet(),
            staticLayerImages = emptyMap(),
            width = 960,
            height = 540,
            unitsPerPixel = 20.0,
        ),
        mapImage: BufferedImage,
        mapSource: AssetSource?,
        timeline: OperationTimeline = OperationTimeline(),
        generatedImageAssets: List<OperationGeneratedImage> = emptyList(),
        additionalDataJson: ByteArray? = null,
    ) = OperationSaveRequest(
        operationId = operationId,
        operationName = operationName,
        createdAt = createdAt,
        updatedAt = updatedAt,
        camera = camera,
        settings = settings,
        mapImage = mapImage,
        mapAssetSource = mapSource,
        timeline = timeline,
        generatedImageAssets = generatedImageAssets,
        additionalDataJson = additionalDataJson,
    )

    private fun assertFlatCustomProperties(savePath: Path) {
        ZipFile(savePath.toFile()).use { zip ->
            val ledgerJson = OperationSaveJson.objectMapper.readTree(zip.getInputStream(zip.getEntry("ledger.json")))
            val templateJson = ledgerJson["entries"][0]["unitTemplate"]["template"]
            val unitJson = ledgerJson["entries"][1]["objectData"]

            assertThat(templateJson["role"].asText(), equalTo("screen"))
            assertThat(templateJson["echelon"].asText(), equalTo("platoon"))
            assertThat(templateJson.has("customProperties"), equalTo(false))
            assertThat(unitJson["callsign"].asText(), equalTo("R1"))
            assertThat(unitJson["morale"].asText(), equalTo("steady"))
            assertThat(unitJson.has("customProperties"), equalTo(false))
        }
    }

    private fun ZipFile.read(name: String): ByteArray =
        getInputStream(getEntry(name)).use { it.readBytes() }
}

private val LoadedOperation.mapImage get() = renderData.baseImage
private fun List<OperationChangeSet>.toTimeline() = fold(OperationTimeline()) { timeline, change ->
    if (change.notes.isEmpty()) timeline.recordChange(change)
    else timeline.record(OperationTimelineEntry(change, MapViewerLedgerEntryKind.NOTE, "Note change"))
}

private fun objectChange(before: OperationObject? = null, after: OperationObject? = null) =
    OperationChangeSet(objects = listOf(OperationValueChange(before, after)))

private fun noteChange(before: OperationNote? = null, after: OperationNote? = null) =
    OperationChangeSet(notes = listOf(OperationValueChange(before, after)))
