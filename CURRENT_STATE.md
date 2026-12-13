# CURRENT_STATE — Bob's Bunny: Carrot City

> Read this file FIRST before creating a branch or editing code. See `AGENTS.md` for the 4-Rule Single-Lane Protocol.

- **Blessed `main` SHA:** `bda0b0a` (verified 2026-12-13 after squash-merging `#30`)
- **Open Feature/Fix PRs:** `0`
- **Playable Build Status:**
  - `main` includes `#30` (`feat/nextgen-3d-gameplay-and-court`): Blender-sculpted PBR-textured armature-rigged GLB asset upgrade, sky dome, cloud ring, cosmic court arena, Carrot City plaza, and NextGen3DWorldView wiring.
  - Headless Blender pipeline (`scripts/blender/build_nextgen_assets.py`) generates all 9 upgraded GLB assets.
  - 5 characters with 36-joint armatures and 22 animation clips, sculpted arena/city/sky assets.
  - `./gradlew testDebugUnitTest` passing, `python3 scripts/zies_gate.py` ZIES gate passing.
  - Prior features preserved: 22 rigged `.glb` character/boss rigs, 10 worlds, `CarrotStyleComboEngine`, `24K Carrot Crown Finale`, iOS/Android bundle config.

## Canon & Visual Lock (Do Not Regress)

- Maintain full rigged 3D `.glb` character/world/boss fidelity matching flagship studio quality (do not replace sculpted/rigged meshes with placeholder boxes or unrigged stand-ins).
- Preserve Blender-sculpted PBR assets, armature rigs, and 22-clip animation order in all characters.
- Preserve sky dome, cloud ring, and cosmic court arena asset-file loading in `NextGen3DWorldView.kt`.
- Preserve `com.bluephoenixstudios.bobsbunnycarrotcity` compatibility identifiers and `Info.plist` `CFBundleExecutable` configuration.

## Next Single Priority Task

1. Runtime-smoke on physical device (SM-T227U or equivalent) to verify Filament PBR rendering of sky dome, cloud ring, arena, and rigged characters with GPU.
2. Cut TestFlight iOS archive and Google Play Internal `.aab` build from `origin/main`.
3. Any device-smoke fixes go into **one** PR branch off fresh `origin/main`.
