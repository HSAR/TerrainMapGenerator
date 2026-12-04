package io.hsar.mapgenerator.commandgui

import io.hsar.mapgenerator.commandgui.compose.ComposeMapViewerWindow

/** Public entry point for the Compose desktop viewer. */
class MapViewerFrame(
    private val renderMap: (MapViewerSettings) -> MapViewerRenderData,
    private val initialSettings: MapViewerSettings = MapViewerSettings(),
    private val initialSetupInputs: MapViewerSetupInputs = MapViewerSetupInputs(),
    private val featureFlags: Set<MapViewerFeatureFlag> = emptySet(),
) {
    fun showWindow() {
        MapViewerFeatureFlags.initialize(featureFlags)
        ComposeMapViewerWindow().showWindow(renderMap, initialSettings, initialSetupInputs)
    }
}
