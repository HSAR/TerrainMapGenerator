# Compose migration tracker

Compose is the desktop viewer. The KorGE compatibility release ended before Phase 6 removal. This file tracks remaining product and release checks; completing a test suite alone does not close a manual release check.

| Item | Current state | Completion evidence |
| --- | --- | --- |
| Explicit KorGE fallback | Removed in Phase 6 | `show-gui` uses Compose directly; `--viewer=korge` is rejected. |
| Layer selection in Compose | `enabledLayerIds` is persisted, but Compose paints the supplied base map and grid directly | Add a separately scoped layer-selection implementation and verify rendering, toggles, and persistence. |
| Physical display matrix | The documented renderer run covered two attached 100% scale monitors; 125% and 150% are covered by deterministic fixtures | Exercise the packaged app on physical 125% and 150% displays when available and record the results under ignored build reports. |
| KorGE removal (Phase 6) | Complete | `testAll` and `:render:portableSmoke` passed on 4 December 2026. The packaged archive contains no KorGE/korlibs entries; the source boundary test rejects their return. |

The protected behavior and migration boundaries remain in [`command-gui/AGENTS.md`](../command-gui/AGENTS.md). Add any newly found parity gap here with a concrete reproduction and completion check before closing it.

On 3 December 2026, the no-argument Windows launcher and `show-gui --viewer=korge` both reached their launchpads and opened the same disposable format-6 operation. Both displayed the blue 48 × 32 map at its saved centered 1× view and the applied Operation Start entry. The packaged check also caught and prompted fixes for the fallback option parser, premature viewer shutdown, and a Compose crash when opening the native file picker.
