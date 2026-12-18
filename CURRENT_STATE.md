# CURRENT_STATE — Bob's Bunny: Carrot City

> Read this file FIRST before creating a branch or editing code. See `AGENTS.md` for the 4-Rule Single-Lane Protocol.

- **Blessed `main` SHA:** `6da03f9` (verified 2026-12-18 after merging `#31`)
- **Open Feature/Fix PRs:** `0`
- **Playable Build Status:**
  - `main` includes `#31` (`feat/seraph-wave2-bob-flagship`): SERAPH-ZERO Wave 2D — dual-skin Bob character system with Meshy AI-generated PBR models, 3-tier LOD, shared 36-joint skeleton, 22 animation clips, 6 morph targets, and in-game skin toggle.
  - `main` includes `#30` (`feat/nextgen-3d-gameplay-and-court`): Blender-sculpted PBR-textured armature-rigged GLB asset upgrade, sky dome, cloud ring, cosmic court arena, Carrot City plaza, and NextGen3DWorldView wiring.
  - 6 production Bob GLBs: Classic + Adventure at 3 LOD tiers (high/medium/low), all sharing identical 36-joint armature, 22 alphabetical animation clips, and 6 morph targets.
  - `BobSkin` enum with CLASSIC/ADVENTURE variants; skin toggle button wired in HUD.
  - Headless Blender rigging pipeline (`scripts/blender/rig_meshy_bob.py`) for unrigged Meshy models.
  - `./gradlew assembleDebug` BUILD SUCCESSFUL, `./gradlew testDebugUnitTest` BUILD SUCCESSFUL.
  - Prior features preserved: sky dome, cloud ring, cosmic court arena, 10 worlds, `CarrotStyleComboEngine`, `24K Carrot Crown Finale`, iOS/Android bundle config.

## Production Assets (Do Not Delete)

| File | Variant | LOD | Verts | Joints | Anims | Morphs |
|------|---------|-----|-------|--------|-------|--------|
| `assets/models/characters/bobs_bunny_classic.glb` | Classic | High | 16,415 | 36 | 22 | 6 |
| `assets/models/characters/bobs_bunny_classic_lod1.glb` | Classic | Medium | 10,478 | 36 | 22 | 6 |
| `assets/models/characters/bobs_bunny_classic_lod2.glb` | Classic | Low | 6,161 | 36 | 22 | 6 |
| `assets/models/characters/bobs_bunny_adventure.glb` | Adventure | High | 17,245 | 36 | 22 | 6 |
| `assets/models/characters/bobs_bunny_adventure_lod1.glb` | Adventure | Medium | 10,893 | 36 | 22 | 6 |
| `assets/models/characters/bobs_bunny_adventure_lod2.glb` | Adventure | Low | 6,184 | 36 | 22 | 6 |
| `assets/models/characters/source_meshy/bob_classic_meshy_source.glb` | Classic | Source | — | — | — | — |
| `assets/models/characters/source_meshy/bob_adventure_meshy_source.glb` | Adventure | Source | — | — | — | — |

## Canon & Visual Lock (Do Not Regress)

- Maintain full rigged 3D `.glb` character/world/boss fidelity matching flagship studio quality (do not replace sculpted/rigged meshes with placeholder boxes or unrigged stand-ins).
- Preserve Blender-sculpted PBR assets, armature rigs, and 22-clip animation order in all characters.
- Preserve both Meshy high-resolution source models permanently (`source_meshy/` directory).
- Preserve sky dome, cloud ring, and cosmic court arena asset-file loading in `NextGen3DWorldView.kt`.
- Preserve `BobSkin` enum and dual-skin toggle functionality.
- Preserve `com.bluephoenixstudios.bobsbunnycarrotcity` compatibility identifiers and `Info.plist` `CFBundleExecutable` configuration.

## Next Single Priority Task

1. Runtime smoke test on physical Android device (SM-T227U or equivalent) to verify Filament PBR rendering of both Bob skins, animation playback, skin toggle, and LOD switching with GPU.
2. Any device-smoke fixes go into **one** PR branch off fresh `origin/main`.
3. After runtime qualification, continue SERAPH-ZERO production: apply qualified pipeline to remaining characters (Roxy Sparks, Sly Scout Fox, Wrench Fox, Don Foxone, and roster).
