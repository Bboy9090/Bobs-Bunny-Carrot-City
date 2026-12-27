# CURRENT_STATE — Bob's Bunny: Carrot City

> Read this file FIRST before creating a branch or editing code. See `AGENTS.md` for the 4-Rule Single-Lane Protocol.

- **Blessed `main` SHA:** `7013c9a` (verified 2026-12-27 after squash-merging `#45` Roxy Sparks and `#46` unique enemy models)
- **Open Feature/Fix PRs:** `0`
- **SERAPH-ZERO Status:** ALL 11 WAVES COMPLETE (PRs #30–#41 merged)
- **Playable Build Status:**
  - `main` includes `#44` (`feat/title-screen-game-flow`): Traditional game flow — TitleScreen ("TAP TO START"), MainMenuScreen (Story Mode / Free Play / Multiplayer / Settings), app launches at title screen, Story Mode routes to 3D Carrot City, Free Play routes to stage roster Hub. Scrollable menu for short landscape screens. 417 Kotlin tests passing.
  - `main` includes `#43` (`feat/g14-g15-stage-impact-skin`): G14-G15 graded 3D camera impact and live stage skin selection.
  - `main` includes `#42` (`feat/g12-ambient-lighting`): G12-G16 cinematic gameplay evolution — G12 ambient lighting.
  - `main` includes `#41` (`feat/wave11-final-integration`): Wave 11 (FINAL) — `PlayerProfileStateDerivedTest` (player profile derived state), `CarrotStyleComboAdvancedTest` (advanced combo chains), `CosmicCourtAdvancedTest` (advanced court scenarios), `LevelBuilderEdgeCaseTest` (level builder edge cases). 76 new tests → 411+ total Kotlin tests across 51 classes.
  - `main` includes `#40` (`feat/wave10-audio-ui-integration`): Wave 10 — `BobLodResolverTest` (11 tests), `BiomeAndMutatorIntegrityTest` (11 tests), `TrophyAndQuestEvaluationTest`, `CityMusicDirectorEdgeCaseTest`, `CourtBallisticsExtendedTest`. 341 total Kotlin tests across 47 classes.
  - `main` includes `#39` (`feat/wave9-persistence-tests`): Wave 9 — `GameProgressRepositoryTest` (JVM persistence & durability tests for save/load, idempotency, corruption recovery). Test count rising.
  - `main` includes `#38` (`feat/wave8-hub-engine-and-render-parity`): Wave 8 — `NextGen3DWorldView.kt` Bob-only `FilamentBobFace` allocation parity (`withFace`), plus `CarrotCityHubEngineTest` (10 tests), `PlayerProfileStateTest` (4 tests), `FilamentBudgetProfileTest` (3 tests). 271/271 JVM unit tests across 42 classes.
  - `main` includes `#37` (`feat/wave7-filament-render-and-coverage`): Wave 7 — `StageRenderOptimizer` (`planStageEnemyPools`, `stageEnemyClip`, `isStageActorInView`), `FilamentBudgetProfile` / `resolveModelBudgetProfile`, shared enemy GLB pooling + Bob-only face allocation + per-actor `TransformChangeGate` + zero-allocation `enemyDrawCounts` draw loop + offscreen goal culling in `StageFilamentView.kt`, plus `StageRenderOptimizerTest` (5 tests), `CityVitalityAndCombatWindowTest` (2 tests), `GameCatalogIntegrityTest` (3 tests). 254/254 JVM unit tests across 39 classes.
  - `main` includes `#36` (`feat/wave6-animation-performance`): Wave 6 — `CartoonChaosCombatEngineTest` (40 tests: combo chains L1→L2→L3, anti-spam diminishing returns, Chaos Chain multiplier tiers, dodge invuln & parry windows, teamwork energy, all 7 Duo Finisher types, NaN safety), `CosmicCourtEngineTest` (39 tests: shooting/scoring, passing, crossover/ankle breaker, steal/block, specials, clock/overtime, rematch, ball events, NaN safety). 244 total Kotlin tests.
  - `main` includes `#35` (`feat/wave5-registry-hardening`): Wave 5 — eliminated last hardcoded GLB path in `NextGen3DWorldView.kt` (now routes through `stageHeroModelPath`), added `CartoonStageEngineTest` (21 tests covering jump mechanics, troll dash, physics, star calculation, style combos, swag meter, fall rescue), `LevelBuilderTest` (15 tests covering standard/boss/boss-rush modes, enemy spawning, power-up placement), expanded `CharacterAssetRegistryTest` (+2 tests for GLB suffix and hero path uniqueness). Zero hardcoded GLB paths remain in production code.
  - `main` includes `#34` (`feat/wave4-world-registry`): Wave 4 — `WorldAssetRegistry` centralizing all 15 `BiomeTheme` → world GLB path resolution plus `BiomeSkyRgb` stage sky lighting, named scene constants (New Carrot City, Cosmic Court Arena, Sky Dome, Cloud Ring), 25-entry SHA256 GLB packaging manifest with binary validation tests, CI hardening.
  - `main` includes `#33` (`feat/wave3-roster-expansion`): Wave 3 — centralized `VillainAssetRegistry` mapping all 12 `EnemyKind` entries to GLB asset paths, `stageEnemyHeight()` boss/minion scaling, crash fix in `StageFilamentView` (10 of 12 enemy kinds previously hit `error()`), refactored `NextGen3DWorldView` to use registry, 7 unit tests including full `GameCatalog` cross-validation and Boss Rush Gauntlet verification.
  - `main` includes `#32` (`feat/wave2h-3e-carrot-city-overhaul`): Wave 2H-3E — audio engine (CartoonSoundEngine, CityMusicDirector, 5 music tracks, 20 SFX), repaired legacy 3D assets (roxy_sparks, don_foxone, sly_scout_fox, wrench_fox GLBs), gameplay systems (CityWorldCollision, CourtBallistics, CombatActionWindow, CityVitality, StudioLevel), 3D UI (StageFilamentView, BobFacialPerformance, FilamentBobFace, ActionAccentOverlay), generation-aware GLB validator, and test reconciliation across all 3D test suites.
  - `main` includes `#31` (`feat/seraph-wave2-bob-flagship`): SERAPH-ZERO Wave 2D — dual-skin Bob character system with Meshy AI-generated PBR models, 3-tier LOD, shared 36-joint skeleton, 22 animation clips, 6 morph targets, and in-game skin toggle.
  - `main` includes `#30` (`feat/nextgen-3d-gameplay-and-court`): Blender-sculpted PBR-textured armature-rigged GLB asset upgrade, sky dome, cloud ring, cosmic court arena, Carrot City plaza, and NextGen3DWorldView wiring.
  - 6 production Bob GLBs: Classic + Adventure at 3 LOD tiers (high/medium/low), all sharing identical 36-joint armature, 22 alphabetical animation clips, and 6 morph targets.
  - `BobSkin` enum with CLASSIC/ADVENTURE variants; skin toggle button wired in HUD.
  - Generation-aware GLB validator (`tools/validate_bobs_bunny_glbs.py`): auto-detects legacy vs. Blender-era assets and applies the correct validation profile.
  - All 3D test suites green: `test_rig_skinning.py` (12 tests / 47 subtests), `test_generator_reproducibility.py`, `test_bob_dual_skin_contract.py`, `test_legacy_static_world_basis.py`.
  - Kotlin unit tests green (411+ tests / 51 classes): `CartoonChaosCombatEngineTest` (40), `CosmicCourtEngineTest` (39), `CartoonStageEngineTest` (21), `LevelBuilderTest` (15), `CarrotCityHubEngineTest` (10), `PlayerProfileStateTest` (4), `FilamentBudgetProfileTest` (3), `StageRenderOptimizerTest` (5), `CityVitalityAndCombatWindowTest` (2), `GameCatalogIntegrityTest` (3), `CharacterAssetRegistryTest`, `VillainAssetRegistryTest` (7), `WorldAssetRegistryTest` (5), `GlbManifestUnitTest`, `BobLodResolverTest` (11), `BiomeAndMutatorIntegrityTest` (11), `TrophyAndQuestEvaluationTest`, `CityMusicDirectorEdgeCaseTest`, `CourtBallisticsExtendedTest`, `GameProgressRepositoryTest`, `PlayerProfileStateDerivedTest`, `CarrotStyleComboAdvancedTest`, `CosmicCourtAdvancedTest`, `LevelBuilderEdgeCaseTest`.
  - Headless Blender rigging pipeline (`scripts/blender/rig_meshy_bob.py`) for unrigged Meshy models.
  - `WorldAssetRegistry`: centralized `BiomeTheme → world GLB` path resolution for all 15 biomes, `BiomeSkyRgb` stage sky lighting, named scene constants.
  - `VillainAssetRegistry`: centralized `EnemyKind → GLB` mapping for all 12 enemies (6 minions + 6 bosses), eliminates crash-on-spawn for unregistered kinds.
  - Villain GLBs on disk: `sly_scout_fox.glb`, `wrench_fox.glb`, `don_foxone.glb`, `great_furtini.glb`, `empress_bunzilla.glb`, `zephyr_drone_boss.glb`, `mecha_fox.glb`, `gladiator_fox.glb`, `illusion_phantom.glb`, `golden_guardian_boss.glb`, `omega_animator_boss.glb` (11 models covering all 12 kinds; STREET_SWEEPER shares sly_scout_fox).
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
- Preserve `VillainAssetRegistry` exhaustive coverage of all 12 `EnemyKind` entries — no `error()` fallbacks.
- Preserve `WorldAssetRegistry` exhaustive coverage of all 15 `BiomeTheme` entries and named scene constants.
- Zero hardcoded GLB paths in production code — all model loading routes through `CharacterAssetRegistry`, `VillainAssetRegistry`, or `WorldAssetRegistry`.

## Next Single Priority Task

1. ~~Wave 11~~ — COMPLETE. All 11 SERAPH-ZERO waves merged (PRs #30–#41).
2. ~~Runtime smoke test~~ — PASSED on SM-T227U (all 5 checkpoints green).
3. ~~Title screen & game flow~~ — COMPLETE (PR #44 merged). App now launches: Title → MainMenu → Story Mode (3D City) / Free Play (Hub).
4. Enrich Story Mode: add narrative intro, mission discovery system, and NPC quest flow in the 3D Carrot City open world.
5. ~~Unique enemy models~~ — COMPLETE (PR #46 merged). All 12 EnemyKind entries now have unique GLBs (11 models, STREET_SWEEPER shares sly_scout_fox). Roxy Sparks rigged (PR #45 merged).
6. Next: Enrich character roster, add narrative intro / NPC quest flow, or implement drag-pad controls.
