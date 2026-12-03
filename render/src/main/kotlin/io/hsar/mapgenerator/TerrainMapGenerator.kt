package io.hsar.mapgenerator

import com.raylabz.opensimplex.Range
import io.hsar.mapgenerator.contourgenerator.TopographyGenerator
import io.hsar.mapgenerator.contourgenerator.TopographyRenderer
import io.hsar.mapgenerator.contourgenerator.TopographyRequest
import io.hsar.mapgenerator.contourgenerator.TerrainProfile
import io.hsar.mapgenerator.graph.Cell
import io.hsar.mapgenerator.graph.GraphUtils
import io.hsar.mapgenerator.graph.GraphUtils.relax
import io.hsar.mapgenerator.graph.GraphUtils.toAdjacentMap
import io.hsar.mapgenerator.graph.Line
import io.hsar.mapgenerator.graph.scale
import io.hsar.mapgenerator.graph.toLine
import io.hsar.mapgenerator.graph.toPoint
import io.hsar.mapgenerator.graph.toPointD
import io.hsar.mapgenerator.grid.Coord
import io.hsar.mapgenerator.grid.GridLayer
import io.hsar.mapgenerator.grid.GridLayerBuilder
import io.hsar.mapgenerator.image.PathRenderer
import io.hsar.mapgenerator.random.PointGenerator
import org.apache.logging.log4j.LogManager
import org.apache.logging.log4j.Logger
import org.kynosarges.tektosyne.geometry.RectD
import org.kynosarges.tektosyne.geometry.Voronoi
import java.awt.Color
import java.awt.image.BufferedImage
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.floor
import kotlin.math.roundToInt

class TerrainMapGenerator(
    val metresPerPixel: Double,
    val metresPerContour: Double,
    val height: Int,
    val width: Int,
    private val graphMapWidthMetres: Double = width * metresPerPixel,
    private val graphMapHeightMetres: Double = height * metresPerPixel,
    seed: Long = System.currentTimeMillis(),
    terrainProfile: TerrainProfile = TerrainProfile.SEEDED,
    noiseScale: Double = 1_750.0,
) {

    init {
        logger.info("Creating map images ${width}px wide by ${height}px high at $metresPerPixel metres per pixel.")
    }

    private val seedSource = Random(seed)
    private val graphSeed = seedSource.nextLong()
    private val facilitySeed = seedSource.nextLong()
    private val gridSeed = seedSource.nextLong()

    private val topography = TopographyGenerator.generate(
        TopographyRequest(
            width = width,
            height = height,
            seed = seed,
            worldUnitsPerPixel = metresPerPixel,
            noiseScale = noiseScale,
            terrainProfile = terrainProfile,
            contourLevels = contourLevels(metresPerContour),
        ),
    )
    val resolvedTerrainProfile: TerrainProfile
        get() = topography.resolvedTerrainProfile
    private val graphData by lazy { graphCache.getOrPut(cacheKey) { buildGraphData() } }

    fun generateGraphImage(): BufferedImage {
        val facilityRandom = Random(facilitySeed)
        val graphScale = 1 / metresPerPixel
        val graph = graphData.scale(graphScale)

        val graphImage: BufferedImage = io.hsar.mapgenerator.image.ImageBuilder(width = width, height = height)
            .fillTransparent()
            .also { imageBuilder ->
                val cellImageRenderer = io.hsar.mapgenerator.image.CellImageRenderer(imageBuilder)
                val facilityRenderer = io.hsar.mapgenerator.image.FacilityRenderer(metresPerPixel, imageBuilder, facilityRandom)

                PathRenderer(metresPerPixel, imageBuilder).drawPaths(graph.siteJoins)

                graph.mapCells.forEach { cell ->
                    cellImageRenderer.drawCell(cell)
                    facilityRenderer.drawFacility(cell)
                }
            }.build()

        return graphImage
    }

    fun generateHeightImage(): BufferedImage = TopographyRenderer.renderHeight(topography)

    fun generateContourImage(): BufferedImage = TopographyRenderer.render(topography)

    fun generateGridImage(colour: Color = io.hsar.mapgenerator.grid.GridPalettes.DEFAULT.lineColour): BufferedImage {
        val imageBuilder = io.hsar.mapgenerator.image.ImageBuilder(width = width, height = height)
            .also { it.fillTransparent() }
        io.hsar.mapgenerator.grid.GridLayerPainter.draw(imageBuilder, generateGridLayer(colour = colour))
        return imageBuilder.build()
    }

    fun generateGridLayer(colour: Color = io.hsar.mapgenerator.grid.GridPalettes.DEFAULT.lineColour): GridLayer = GridLayerBuilder.build(
        width = width,
        height = height,
        gridScale = io.hsar.mapgenerator.image.GridRenderer.ONE_KM_GRID_SQUARES,
        unitsPerPixel = metresPerPixel,
        random = Random(gridSeed),
        colour = colour,
    )

    fun generateGridLayer(
        mapId: String?,
        verticalLineNumberStart: Coord?,
        horizontalLineNumberStart: Coord?,
        colour: Color = io.hsar.mapgenerator.grid.GridPalettes.DEFAULT.lineColour,
    ): GridLayer = GridLayerBuilder.build(
        width = width,
        height = height,
        gridScale = io.hsar.mapgenerator.image.GridRenderer.ONE_KM_GRID_SQUARES,
        unitsPerPixel = metresPerPixel,
        random = Random(gridSeed),
        mapId = mapId,
        verticalLineNumberStart = verticalLineNumberStart,
        horizontalLineNumberStart = horizontalLineNumberStart,
        colour = colour,
    )

    companion object {
        private val logger: Logger = LogManager.getLogger(TerrainMapGenerator::class.java)

        private const val POINTS_PER_MAP_HEIGHT_METRE = 90.0 // Roughly 25 points at 1920x1080 with 2m/px.
        val SAMPLE_SIZE = 0.02
        private val graphCache = ConcurrentHashMap<GraphCacheKey, GraphData>()
    }

    private val cacheKey = GraphCacheKey(
        seed = seed,
        widthMetres = graphMapWidthMetres,
        heightMetres = graphMapHeightMetres,
    )

    private fun buildGraphData(): GraphData {
        val numPoints = (graphMapHeightMetres / POINTS_PER_MAP_HEIGHT_METRE).roundToInt().coerceAtLeast(3)

        val clipRect = RectD(0.0, 0.0, graphMapWidthMetres, graphMapHeightMetres)
        val rangeX = Range(0.0, graphMapWidthMetres)
        val rangeY = Range(0.0, graphMapHeightMetres)
        val graphRandom = Random(graphSeed)
        val points = (0..numPoints).map { PointGenerator.randomDoublePoint(rangeX, rangeY, graphRandom) }
        val graph = points
            .map {
                it.toPoint(rangeX, rangeY).toPointD()
            }
            .let { adjustedPoints ->
                Voronoi.findAll(adjustedPoints.toTypedArray(), clipRect)
            }
            .relax(graphMapHeightMetres, graphMapWidthMetres)

        val regions = graph.voronoiRegions().map { it.map { it.toPoint() } }
        val sites = graph.generatorSites.map { it.toPoint() }
        val vertices = graph.voronoiVertices.map { it.toPoint() }
        val siteJoins = graph.voronoiEdges.map { it.toLine(sites, vertices) }
        val mapCells = GraphUtils.generateCells(
            sites, regions, graph.voronoiEdges.toAdjacentMap()
        )
        return GraphData(
            sites = sites,
            regions = regions,
            siteJoins = siteJoins,
            mapCells = mapCells,
        )
    }

    private data class GraphCacheKey(
        val seed: Long,
        val widthMetres: Double,
        val heightMetres: Double,
    )

    private data class GraphData(
        val sites: List<io.hsar.mapgenerator.graph.Point>,
        val regions: List<List<io.hsar.mapgenerator.graph.Point>>,
        val siteJoins: List<Line>,
        val mapCells: List<Cell>,
    ) {
        fun scale(factor: Double) = GraphData(
            sites = sites.scale(factor),
            regions = regions.map { it.scale(factor) },
            siteJoins = siteJoins.map { it.scale(factor) },
            mapCells = mapCells.map { it.scale(factor) },
        )
    }

    internal fun graphPointCount(): Int = (graphMapHeightMetres / POINTS_PER_MAP_HEIGHT_METRE).roundToInt().coerceAtLeast(3) + 1
}

private fun contourLevels(metresPerContour: Double): List<Double> =
    (metresPerContour / TERRAIN_ELEVATION_RANGE_METRES)
        .coerceIn(MINIMUM_NORMALIZED_CONTOUR_INTERVAL, 0.25)
        .let { interval -> (1 until floor(1.0 / interval).toInt()).map { it * interval } }

private const val TERRAIN_ELEVATION_RANGE_METRES = 400.0
private const val MINIMUM_NORMALIZED_CONTOUR_INTERVAL = 0.025
