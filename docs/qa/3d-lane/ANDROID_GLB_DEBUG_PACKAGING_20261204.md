# Bob's Bunny: Carrot City — Android debug GLB delivery gate (2026-12-04)

Status: **REAL — AUTOMATED TESTED: container bytes and asset access only.**
Status: **NOT IMPLEMENTED: GPU skinning, GLB animation playback in game, rendered approved characters.**
This does not certify physical device, signed release, FPS, full playthrough or store compliance.

- Exact branch lineage: `feat/bobs-bunny-3d-lane-20261204-glb-import` → repaired rig candidate PR #21 @ `4100a332e060c4ae6e2d7d04aaa5323a2b20a90f` → this isolated candidate.
- Source GLBs remain unmodified. Debug-only Android source set includes `assets/models/**`, including `SHA256SUMS`; no release asset source set was added.
- New `GlbContainer.parse` strictly rejects wrong magic, version, length, bad chunk boundaries, incorrect ordering, duplicate/missing mandatory chunks; it extracts JSON and BIN bytes. This is **not** a glTF scene loader.
- Exact debug APK `app/build/outputs/apk/debug/app-debug.apk`: **15,696,248 bytes**, SHA-256 `556e00c965ae54c2a68649eae00fe1e690aa68f143c41b2539c8d3a61cf97389`. Git-independent Python zipfile inspection verified **22/22** embedded GLBs match both the plain-text SHA-256 checksum manifest and local source-model file bytes; no release APK was built.
- `./gradlew --offline testDebugUnitTest assembleDebug assembleDebugAndroidTest --no-daemon --console=plain`: **SUCCESS**, 73 tasks, 34/34 JVM tests (28 existing + 6 GLB container tests), zero errors/failures/skips.
- `./gradlew --offline connectedDebugAndroidTest --no-daemon --console=plain '-Pandroid.testInstrumentationRunnerArguments.class=com.example.myapplication.GlbAssetPackagingInstrumentedTest'`: **SUCCESS**, Android API 37 AVD `Medium_Phone_API_37.0`, exact JUnit XML confirms **1/1** device test, zero errors/failures/skips. The test opens each of the 22 actual APK assets with Android `AssetManager`, verifies SHA-256, parses binary GLB container and checks JSON schema and animation counts for 12 rigged models versus 10 static worlds.
- `python3 scripts/zies_gate.py` remains a separate governance gate; passing it does not certify GLB renderer functionality. Hosted PR CI has not yet run on this candidate.

**Remaining blockers:** repaired art remains pending owner visual approval; native GLES diorama still draws procedural primitives and has no GLB vertex/skin/animation shader pipeline; full Android gameplay and physical-device qualification not performed for imported models; production package ID and signing gates remain blocked. Do not use this debug packaging receipt as release evidence.
