# Compose migration tracker

Compose is the default desktop viewer. KorGE remains available with `show-gui --viewer=korge` during the compatibility release. This file tracks work that remains after the Phase 5 merge; completing a test suite alone does not close a manual release check.

| Item | Current state | Completion evidence |
| --- | --- | --- |
| Explicit KorGE fallback | Retained for one release | Confirm the release boundary before removing `--viewer=korge` and its provider. |
| Layer selection in Compose | `enabledLayerIds` is persisted, but Compose paints the supplied base map and grid directly | Add a separately scoped layer-selection implementation and verify rendering, toggles, and persistence. |
| Physical display matrix | The documented renderer run covered two attached 100% scale monitors; 125% and 150% are covered by deterministic fixtures | Exercise the packaged app on physical 125% and 150% displays when available and record the results under ignored build reports. |
| KorGE removal (Phase 6) | Deferred until the fallback release boundary | Move remaining shared rules out of `korge`, remove KorGE views and dependencies plus `LegacyOperationAdapter`, then simplify the backend selector and facade. Run `testAll` and packaged smoke checks. |

The protected behavior and migration boundaries remain in [`command-gui/AGENTS.md`](../command-gui/AGENTS.md). Add any newly found parity gap here with a concrete reproduction and completion check before closing it.
