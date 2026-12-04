# Compose migration tracker

Compose is the default desktop viewer. KorGE remains available with `show-gui --viewer=korge` because the Compose New Operation screen has not reached feature and behaviour parity. This file tracks work that remains after the Phase 5 merge; completing a test suite alone does not close a manual release check.

| Item | Current state | Completion evidence |
| --- | --- | --- |
| Explicit KorGE fallback | Restored after attempted Phase 6 removal | Keep `--viewer=korge` and its provider until the Compose New Operation gap below is closed. |
| New Operation in Compose | Not yet properly ported; reported during Phase 6 validation | Compare KorGE and Compose side by side for map selection, form values and validation, creation/launch, and Back navigation. Record and fix each discrepancy, then verify the packaged Compose flow before retiring KorGE. |
| Layer selection in Compose | `enabledLayerIds` is persisted, but Compose paints the supplied base map and grid directly | Add a separately scoped layer-selection implementation and verify rendering, toggles, and persistence. |
| Physical display matrix | The documented renderer run covered two attached 100% scale monitors; 125% and 150% are covered by deterministic fixtures | Exercise the packaged app on physical 125% and 150% displays when available and record the results under ignored build reports. |
| Pre-Phase 6 isolation | Implemented with both viewers in the current distribution | Icon export and shared archive tests use neutral types. Legacy camera and tactical adapters live under `korge`. A source boundary test protects shared production code. |
| KorGE removal (Phase 6) | Attempt reverted on 4 December 2026 because New Operation parity is incomplete | After the New Operation gap is closed, remove the KorGE dispatch, views, dependencies, wrappers, and `LegacyOperationAdapter`. Retain the neutral archive codecs and run `testAll`, packaged smoke, and manual New Operation checks. |

The protected behavior and migration boundaries remain in [`command-gui/AGENTS.md`](../command-gui/AGENTS.md). Add any newly found parity gap here with a concrete reproduction and completion check before closing it.

On 3 December 2026, the no-argument Windows launcher and `show-gui --viewer=korge` both reached their launchpads and opened the same disposable format-6 operation. Both displayed the blue 48 × 32 map at its saved centered 1× view and the applied Operation Start entry. The packaged check also caught and prompted fixes for the fallback option parser, premature viewer shutdown, and a Compose crash when opening the native file picker.
