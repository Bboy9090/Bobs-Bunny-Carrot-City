# CURRENT_STATE — Bob's Bunny: Carrot City

> Read this file FIRST before creating a branch or editing code. See `AGENTS.md` for the 4-Rule Single-Lane Protocol.

- **Blessed `main` SHA:** `09fb887f` (verified after merging `#23`, `#27`, and `#28`)
- **Active Feature/Fix PR:** `feat/native-3d-gameplay-qualification` (iOS Simulator build/launch smoke + Swift combo engine + 3D GLB skinning/reproducibility qualification)
- **Verified Runtime & Asset Qualification (2026-12-08):**
  - `python3 tests/test_product_identity.py`: `7/7` passed.
  - `python3 -m unittest tests/3d/test_generator_reproducibility.py tests/3d/test_rig_skinning.py -v`: `8/8` passed (10 world `.glb`s + 12 character/villain rigged `.glb`s rebuild identically and pass skinning/weight validation). Note: `test_skinning_scope.py` needs git ancestor `6da177c5f` (excluded on shallow clones) and `glb_headless_load_test.mjs` needs `playwright`.
  - `swiftc` + `verify_apple_port.swift`: passed (`PASS: Bob's Bunny: Carrot City Apple Swift Engine & 20-Stage Catalog Verified`).
  - `xcodebuild` (`BobsBunnyCarrotCity_iOS`, Xcode 26.5 / iPhoneSimulator 26.5) + `xcrun simctl install`/`launch` on iPhone 17 Simulator (`33E584FA-6DA8-402C-8498-3CDB838F3CBD`): built, installed, launched, and rendered non-blank `1206x2622` UI. Note: `apple-port/` currently renders a SwiftUI 2D stage view rather than the 22 `.glb` meshes; Android Gradle runs in GitHub CI (no local JVM); physical hardware is `NOT TESTED`.

## Canon & Visual Lock (Do Not Regress)

- Maintain full rigged 3D `.glb` character/world/boss fidelity matching flagship studio quality (do not replace sculpted/rigged meshes with placeholder boxes or unrigged stand-ins).
- Preserve `com.bluephoenixstudios.bobsbunnycarrotcity` compatibility identifiers and `Info.plist` `CFBundleExecutable` configuration.

## Next Single Priority Task

1. Wire native 3D SceneKit/WebView/Filament rendering for the 22 `.glb` rigs in `apple-port/` / Android runtime and test on physical iOS/Android hardware (TestFlight + Play Internal `.aab`) off fresh `origin/main`.
