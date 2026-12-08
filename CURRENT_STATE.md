# CURRENT_STATE — Bob's Bunny: Carrot City

> Read this file FIRST before creating a branch or editing code. See `AGENTS.md` for the 4-Rule Single-Lane Protocol.

- **Blessed `main` SHA:** `c2017121` (verified 2026-12-07 after merging `#27`)
- **Open Feature/Fix PRs:** `0` (prior to adding this protocol doc)
- **Playable Build Status:**
  - `main` includes `#23` + `#27` (`fix/ios-bundle-executable-and-android-release`), fixing `apple-port/Info.plist` `CFBundleExecutable` for iOS Simulator/TestFlight, aligning `com.bluephoenixstudios.bobsbunnycarrotcity`, and wiring Android release assets (`Android CI/Unit Tests` + `Product identity source` passing).
  - Features 22 repaired `.glb` character/boss rigs, 10 worlds, `CarrotStyleComboEngine`, and `24K Carrot Crown Finale`.

## Canon & Visual Lock (Do Not Regress)

- Maintain full rigged 3D `.glb` character/world/boss fidelity matching flagship studio quality (do not replace sculpted/rigged meshes with placeholder boxes or unrigged stand-ins).
- Preserve `com.bluephoenixstudios.bobsbunnycarrotcity` compatibility identifiers and `Info.plist` `CFBundleExecutable` configuration.

## Next Single Priority Task

1. Cut and runtime-smoke the TestFlight iOS archive and Google Play Internal `.aab` build directly from `origin/main`.
2. Any device-smoke fixes go into **one** PR branch off fresh `origin/main`.
