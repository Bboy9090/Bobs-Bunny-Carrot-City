# REALITY AUDIT — `Bobs-Bunny-Carrot-City`

**Audited:** 2026-12-08 05:33 UTC (updated from 2026-11-27 desktop audit)
**Governing Standard:** Zero Illusion Engineering Standard (ZIES v1.0 — see `ZERO_ILLUSION_STANDARD.md`)
**Desktop / Mobile Artifacts:** `dist_windows/BobsBunnyCarrotCity.exe` + `apple-port/BobsBunnyCarrotCity.xcodeproj` (`BobsBunnyCarrotCity_iOS`) + `assets/models/` (22 GLBs)
**Overall Evidence Classification:** `SIMULATOR & UNIT VERIFIED (Apple iOS Simulator Launch + Swift Engine + 3D GLB Rigging Tests; Android CI-Only; Physical Device NOT TESTED)`
**UI / Runtime Source:** Playable 60 FPS Windows Canvas port + native SwiftUI `BobsBunnyAppleRootView` + `CarrotStyleComboEngine.swift` + Kotlin Android app (`app/`)

## Verified Real Capabilities
- **[REAL — 2026-12-08]** `xcodebuild` (`BobsBunnyCarrotCity_iOS`) succeeded (`CODE_SIGNING_ALLOWED=NO`, Xcode 26.5 / iPhoneSimulator 26.5); `xcrun simctl install` + `launch com.bluephoenixstudios.bobsbunnycarrotcity` on iPhone 17 Simulator rendered a live non-blank `1206x2622` UI.
- **[REAL — 2026-12-08]** `verify_apple_port.swift` (`swiftc`) verified 6 canonical heroes, 20 stages across 11 worlds, 5 Carrot Legend Moves, variety combo scoring, `24K Carrot Finale` gates, and `peakRank` preservation.
- **[REAL — 2026-12-08]** `tests/3d/test_generator_reproducibility.py` & `tests/3d/test_rig_skinning.py` (`8/8` OK) verified deterministic rebuilds and binary skinning/weight invariants for all 10 world GLBs and 12 rigged character/villain GLBs; `tests/test_product_identity.py` (`7/7` OK) passed.
- **[REAL — 2026-11-27]** Playable 60 FPS Windows Canvas desktop port launch verified.

## Unresolved Blockers, Limitations & Unverified Scope
- **[LIMITATION]** `apple-port/BobsBunnyCarrotCityAppleApp.swift` renders a SwiftUI 2D stage view rather than live 3D `.glb` meshes from `assets/models/`.
- **[UNVERIFIED LOCALLY]** `tests/3d/test_skinning_scope.py` requires full git history commit `6da177c5f` (unavailable in shallow clone), `tests/3d/glb_headless_load_test.mjs` requires Playwright, and Android Gradle did not run locally (no local JVM; verified in GitHub CI).
- **[NOT TESTED]** Physical iOS and Android device runtime remains `NOT TESTED`.

