# Bob's Bunny: Carrot City — 3D rig skinning repair candidate

December 4, 2026. DRAFT / NOT OWNER-APPROVED / NOT RELEASED.

Source 3D model integration PR #20: https://github.com/Bboy9090/Bobs-Bunny-Carrot-City/pull/20.
Exact source commit: 6da177c5f684baf479e59711c1fde2c850e3df99.

## Root cause and non-destructive correction

Six rigged GLBs violated Khronos glTF 2.0 skinning validation because some vertices contained two nonzero weights for the SAME joint index. The previous generator normalized the weights but never combined repeated active joint influences. It emitted ACCESSOR_JOINTS_INDEX_DUPLICATE and ACCESSOR_WEIGHTS_NON_NORMALIZED errors.

The candidate generator collapses repeated active bone indices to one bone and accumulates their weights. Already-valid vertices retain their original skin values. Geometry, UVs, normals, morphs, animation channels, hierarchy and material definitions are untouched.

Exactly the six known invalid GLB files changed; the other 16 GLBs remained byte-for-byte identical.

| Candidate rig | Original SHA prefix | Repaired SHA prefix | Bytes |
|---|---|---|---:|
| characters/golden24k_bobs.glb | 2624c1df4cc5 | e2747968c7ee | 1,028,904 |
| characters/sidekick_drone.glb | 09341d491c03 | de32b0c2e635 | 987,304 |
| villains/don_foxone.glb | 85d9c4ee98d0 | 5d881f1382eb | 943,608 |
| villains/empress_bunzilla.glb | cb54b4e92df9 | 8f4e4a2d8eeb | 1,000,384 |
| villains/great_furtini.glb | 8d0e9f5194e3 | 0f1ac6041fcb | 943,552 |
| villains/zephyr_drone_boss.glb | 246cdf5b2edf | 431143552b93 | 987,352 |

The full digest manifest is in assets/models/SHA256SUMS. The source branch and its original GLBs remain unchanged.

## Evidence and validation

- Khronos validator: zero errors in the six repaired rigs (previous error counts 318, 652, 212, 318, 212, 652); all 22 candidate GLBs have zero errors. Other Khronos warnings remain and require separate work.
- Stdlib binary JOINTS_0/WEIGHTS_0 validator: 12 rigged characters passed; 10 worlds passed.
- Unit tests: 10 passed, including negative malformed duplicates, invalid weights and out-of-range joint indices, and deterministic rebuild of all 22 assets.
- Real reference renderer: three.js r160 / headless Mac Chrome ANGLE-SwiftShader: 114 positive and 16 negative checks passed, 0 failures. Twelve skinned models had 22 animation clips each with visible pixel changes (264/264).
- Visual preservation: comparing original-commit and candidate 128-by-128 reference renders found ZERO changed pixels in all 22 images; exact per-model differences and hashes are in docs/qa/3d-lane/rig_skinning_visual_equivalence_20261204.json.
- GLB byte-scoped verification: source JSON metadata identical, and every changed binary byte in the six repaired GLBs was within JOINTS_0 or WEIGHTS_0 buffer views. No visual or animation channels were altered.
- Preview contact sheets in docs/qa/3d-lane/candidate-repaired-rig-preview/ are authentic GLB reference renders; they are not screenshots of the production Android game.

## Limitations and owner signoff

The Android GLES3 diorama renderer DOES NOT YET LOAD these GLB files. Native in-game GLB playback, input handling, performance, store signing and visual art approval remain UNVERIFIED. Reference models remain stylistically simple/low-poly. No commercial release readiness is claimed.

Before promoting these models, obtain owner approval for the rig asset revisions, connect the GLBs to the actual Android game scene, and verify camera, animation, controls, load time, GPU memory, fault handling and sustained performance on emulator and physical hardware.

Keep Draft. Do not merge or publish. All original master models remain available at the preserved source commit.
