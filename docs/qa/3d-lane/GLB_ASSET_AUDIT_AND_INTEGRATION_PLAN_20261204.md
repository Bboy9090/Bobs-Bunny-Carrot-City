# Bob's Bunny: Carrot City — 3D GLB asset audit & integration plan (2026-12-04)

Status reached: **source baseline + headless runtime check in a reference glTF renderer only.**
Not qualified: Android build, Android GLES diorama renderer, emulator, device, signing, store.

## Refs audited (live `git fetch`, 2026-12-04)

| Role | Ref | SHA |
|---|---|---|
| main | `main` | `20785921623f7fa62c5889adb48ed8e0a0b41b1e` |
| 3D master (assets) | `feat/master-3d-meshing-rigging-villains-worlds-20261129` | `3517e66d84456c6de4266aade5b800ba2fc3c1f8` |
| Renderer | `feat/bobs-bunny-3d-diorama` | `3084944ad1946a65f6db7da817a341ddbf9a0897` |
| RPG integration | `feat/bobs-bunny-integration` | `243d8f70aa26a712315ece87f9c2c798aa01ad64` |

## Provenance / license

- GLBs are committed as plain git blobs (no Git LFS; no `.gitattributes`).
- `asset.generator` = `BobsBunny-DuoComboMasterCompiler v2.0` on all 22 files.
- **Re-running `tools/build_bobs_master_3d_universe.py` at 3517e66 (Python 3, stdlib only, in a scratch copy) reproduces all 22 GLBs byte-identically.** So they are procedurally generated from in-repo source code: no third-party meshes, scans, textures or marketplace assets are embedded (0 images/textures in every file).
- No LICENSE / provenance / approval manifest for the models exists on any of the three branches. Owner must record approval and licence for these exact hashes (`assets/models/SHA256SUMS`).

## Per-GLB audit

Validator: Khronos glTF-Validator 2.0.0-dev.3.10 (no issue cap). Headless runtime: three.js 0.160.0 GLTFLoader + WebGLRenderer, Chromium 158 headless, ANGLE/SwiftShader (Vulkan), 128×128; "clips with motion" means the rendered pixels changed between t=0 and a later sample of the clip.

| GLB | bytes | sha256 | nodes | meshes/prims | tris | skins | joints | morphs | clips (dur s) | mats | textures | Khronos E/W | headless px | clips w/ motion |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| `characters/bobs_bunny.glb` | 1011456 | `ba25bcdab8897b85615c5218f83f70b2a161624b88e2b4bbf440e0b3fdc27b53` | 38 | 1/4 | 11092 | 1 | 36 | 5 | 22 (1) | 4 | 0 | 0/704 | 4324 | 22/22 |
| `characters/brick_badger.glb` | 997640 | `ff96198498b550f9e3a8b81298f9fe96e8db5c6dd14079fb77596622dda98ee7` | 37 | 1/4 | 11044 | 1 | 35 | 5 | 22 (1) | 4 | 0 | 0/623 | 5680 | 22/22 |
| `characters/golden24k_bobs.glb` | 1028904 | `2624c1df4cc594c3a34ccc449eb7f043e8383e8615967a1b231954f2b021ce8f` | 39 | 1/4 | 11204 | 1 | 37 | 5 | 22 (1) | 4 | 0 | 318/846 | 4415 | 22/22 |
| `characters/roxy_sparks.glb` | 957412 | `c60b21c1ac10d0050409097b6ea97859d8e01ef89375d550c738469d1291ef41` | 38 | 1/4 | 10416 | 1 | 36 | 5 | 22 (1) | 4 | 0 | 0/675 | 4607 | 22/22 |
| `characters/sidekick_drone.glb` | 987304 | `09341d491c033aaa90e3a2c34750ed603bd6c9cb627d74d76d789be6f9a80048` | 37 | 1/4 | 10820 | 1 | 35 | 5 | 22 (1) | 4 | 0 | 652/857 | 4462 | 22/22 |
| `characters/volt_vixen.glb` | 931520 | `59982821aa5ab2d5f95690455e573ed8571e78f9b3d354168edebdad83ddda17` | 37 | 1/4 | 10092 | 1 | 35 | 5 | 22 (1) | 4 | 0 | 0/675 | 4718 | 22/22 |
| `villains/don_foxone.glb` | 943608 | `85d9c4ee98d0cf311e78a0864d709176e7544679ad3349639d7051141e04d512` | 37 | 1/4 | 10260 | 1 | 35 | 5 | 22 (1) | 4 | 0 | 212/721 | 4889 | 22/22 |
| `villains/empress_bunzilla.glb` | 1000384 | `cb54b4e92df974799a0677e3b1056ef4c3db63a2032d1d0a888e23eddbd7eb94` | 38 | 1/4 | 10924 | 1 | 36 | 5 | 22 (1) | 4 | 0 | 318/846 | 4407 | 22/22 |
| `villains/great_furtini.glb` | 943552 | `8d0e9f5194e319498baec646198e0036de2f74cd269339deeb07b2dbc9172142` | 37 | 1/4 | 10260 | 1 | 35 | 5 | 22 (1) | 4 | 0 | 212/721 | 4553 | 22/22 |
| `villains/sly_scout_fox.glb` | 938228 | `ae6a00d5a1005eb7fc1a4a602d21330555e8cedbcd4c610b7e38fef6c4143116` | 37 | 1/4 | 10248 | 1 | 35 | 5 | 22 (1) | 4 | 0 | 0/649 | 4601 | 22/22 |
| `villains/wrench_fox.glb` | 950980 | `b5cd3ea23a4eb82fdd4abf012e83810e458caa86062db5ccc5db8387453f53f7` | 36 | 1/4 | 10524 | 1 | 34 | 5 | 22 (1) | 4 | 0 | 0/701 | 4588 | 22/22 |
| `villains/zephyr_drone_boss.glb` | 987352 | `246cdf5b2edf4acbaa5fb7d2f59e1fa5b03c03d530be32862f376c23d0df6389` | 37 | 1/4 | 10820 | 1 | 35 | 5 | 22 (1) | 4 | 0 | 652/857 | 4378 | 22/22 |
| `worlds/world_01_new_carrot_city.glb` | 309832 | `9de41e08674698d32723d1f566fa9b945948ebdb130fe2d3d0d27d4b31fe84d1` | 1 | 1/4 | 10448 | 0 | 0 | 0 | 0 (-) | 4 | 0 | 0/0 | 4848 | static |
| `worlds/world_02_san_francis_kale.glb` | 355252 | `543d4ee753e1fc7b46a60eba3699f5dee96c00b7934ed8e831bba225a5a69ade` | 1 | 1/4 | 11992 | 0 | 0 | 0 | 0 (-) | 4 | 0 | 0/0 | 4237 | static |
| `worlds/world_03_toky_oat.glb` | 379516 | `8eda222bfd43d0905492b2955ca08899b7c5473d4427530ab19255bd9d43c1c1` | 1 | 1/4 | 12808 | 0 | 0 | 0 | 0 (-) | 4 | 0 | 0/0 | 5309 | static |
| `worlds/world_04_rome_aine.glb` | 400736 | `9d81dfb0f0d8310549ab2b4f9bd1bc977dc62514572ec390dced82f3b23b6a55` | 1 | 1/4 | 13616 | 0 | 0 | 0 | 0 (-) | 4 | 0 | 0/0 | 4750 | static |
| `worlds/world_05_lond_onion.glb` | 275268 | `81277a572f12102d63d780661f8464c5f8a6fdc16288144953dae0b4e58c5ed1` | 1 | 1/4 | 9276 | 0 | 0 | 0 | 0 (-) | 4 | 0 | 0/0 | 4222 | static |
| `worlds/world_06_mount_vesuvi_apple.glb` | 297924 | `bbb6b6d917d78c85ad1c64ad58bd8b0a9605a08acaf074a7f8ba0f31a2361b36` | 1 | 1/4 | 10068 | 0 | 0 | 0 | 0 (-) | 4 | 0 | 0/0 | 4372 | static |
| `worlds/world_07_rio_de_jalapeno.glb` | 281028 | `ab8234e8474ce9c33dc59dc3401729e166833d74f491bf4b21c808824ddc4465` | 1 | 1/4 | 9480 | 0 | 0 | 0 | 0 (-) | 4 | 0 | 0/0 | 4852 | static |
| `worlds/world_08_chicag_artichoke.glb` | 301100 | `093fcce712ef5b8bed750ffe5271fedcf8013cab9543f8b17a381c15b0481cdf` | 1 | 1/4 | 10160 | 0 | 0 | 0 | 0 (-) | 4 | 0 | 0/0 | 4111 | static |
| `worlds/world_09_cosmic_hare_fortress.glb` | 319592 | `0222c825225de5ca0be77379842d3779fd545184759dba408ddd225f4123af75` | 1 | 1/4 | 10792 | 0 | 0 | 0 | 0 (-) | 4 | 0 | 0/0 | 4166 | static |
| `worlds/world_10_golden_world.glb` | 425088 | `29c3ac9a9128c980a5f70e7b339e9986f240ac995bb374f75faddd2c6060246b` | 1 | 1/4 | 14432 | 0 | 0 | 0 | 0 (-) | 4 | 0 | 0/0 | 4613 | static |

Common to all 12 rigged models: one skinned mesh (4 primitives, 4 PBR materials, no textures), one skin with inverse bind matrices, 25 core humanoid joints (`pelvis … toe_R`) + 3–6 archetype secondary joints (ears/scarf/tail etc.) + 6 sockets = 34–37 joints; 5 morph targets `blink, snarl, roar, pain, focus` with non-zero position deltas; 22 clips `ability_cast, attack_1, attack_2, attack_3, breathing, defeat, dodge, fall, heavy_strike, hit_reaction, idle, jump, landing, parry, roar, run, sprint, victory, walk, fall_glide, dash_slam, hit_stagger`, **every clip exactly 1.0 s**, 19–22 rotation channels each. Worlds: 1 node, 1 mesh, 4 materials, no skin/anim (static dioramas).

### Findings

1. **BROKEN SKIN DATA (Khronos errors) in 6 of 12 rigged GLBs:** `golden24k_bobs` (318), `sidekick_drone` (652), `don_foxone` (212), `empress_bunzilla` (318), `great_furtini` (212), `zephyr_drone_boss` (652). Codes `ACCESSOR_JOINTS_INDEX_DUPLICATE` + `ACCESSOR_WEIGHTS_NON_NORMALIZED` (e.g. a vertex lists joint 7 twice; weight sums 0.926/0.074). Likely cause: `add_vert` receives `j0 == j1` for some archetype segments. three.js still renders and animates them, but strict runtimes/engines may reject or mis-skin. The in-repo `tools/validate_bobs_bunny_glbs.py` reports PASS for all 12 — it does not check this.
2. Warnings on all 12 rigged files: `NODE_SKINNED_MESH_NON_ROOT` (skinned mesh node is parented; transform is ignored per spec) and `ACCESSOR_JOINTS_USED_ZERO_WEIGHT`. Cosmetic but should be cleaned at the generator.
3. Spec drift: `golden24k_bobs` has 37 joints; the generator docstring says 33–36.
4. Every clip is exactly 1.0 s — generated loops, not authored timing. Fine for a placeholder rig set; gameplay timing (attack windows, landing) needs review.
5. No missing rigs and no missing clips: 22/22 files load; 12/12 skinned; 264/264 clips produce visible motion.

The handoff's "25-bone skeleton" is accurate for the core humanoid chain; total joint counts are 34–37.

## Branch ancestry / overlap

```
main 2078592 ─┬─ (0c684ba) ── 0869230 ── 3517e66   3D master  (2 commits; 22 GLBs + desktop_suite WebGL rig studio + tools)
              │
              └─ (490731b) ── 9 commits ── 243d8f7  RPG integration (Android Compose RPG, tests, CI)
                                            └── 63 commits ── 3084944  Renderer (= integration + GLES30 diorama renderer, emulator QA)
```

- **Renderer is a strict descendant of RPG integration** (`merge-base(renderer, integration) = 243d8f7`). Integration is fully contained in the renderer; they are not separate lines.
- 3D master forks from main at `0c684ba`; it shares nothing with the renderer beyond main history. File overlap with renderer: **none** (master touches `assets/models/**`, `desktop_suite/**`, `tools/**`; renderer touches `app/**`, `docs/**`, `scripts/**`, `.github/**`). `git merge-tree` reports zero conflicts.
- The renderer's GLES30 diorama draws **procedural primitives** (`MeshPrimitives.kt`: box/sphere/cylinder/cone) and has **no glTF/GLB loader**. The master GLBs are not yet consumed by the Android app on any branch.

## Integration plan

1. (done here) Isolated branch `feat/bobs-bunny-3d-lane-20261204-glb-import` = renderer tip + `--no-ff` merge of 3D master (lineage of both kept; GLB bytes unchanged). Hash manifest `assets/models/SHA256SUMS` + headless QA `tests/3d`.
2. Art owner: fix the six skin-weight defects **in the generator** (dedupe joints, renormalize), regenerate, review side-by-side, approve the new hashes. Do not hand-edit approved binaries.
3. Android: package `assets/models` into the APK (`sourceSets.main.assets.srcDir`), add a GLB reader (JSON+BIN chunk, accessors) and a GPU-skinning variant of `DioramaShader` (JOINTS_0/WEIGHTS_0, ≤40 joint uniforms), replacing the procedural Bob rig behind a flag with the procedural path as fallback. Alternative: adopt Filament/SceneView (adds ~3–5 MB; needs dependency approval).
4. Qualify on the existing `android-emulator-visual-qa.yml` path: JVM tests for the reader against `SHA256SUMS`, then emulator pixel checks (non-blank + clip motion) per named API level. Then device QA, then signed RC.
5. Keep the 2D archive and #19 as QA reference only.

## Reproduce

```
cd tests/3d && npm ci && node glb_headless_load_test.mjs   # exit 0; out/glb_runtime_report.json
```
