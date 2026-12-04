# Bob's Bunny: Carrot City — isolated Android 37 runtime qualification

Date: 2026-12-04. **Debug QA only — not a release certificate.**

## Source and provenance
- Repository: Bboy9090/Bobs-Bunny-Carrot-City
- Exact source parent: `6da177c5f684baf479e59711c1fde2c850e3df99`
- Qualification worktree/branch: `qa/bobs-android-runtime-20261204`, isolated from dirty 3D rig repair work.
- Debug APK, `app/build/outputs/apk/debug/app-debug.apk`, SHA-256: `dd6b2955dfb762a2a4cfdf79c1b130ef8fd4fc9054411e723458149d5d4a3122`
- Target: Android 37 emulator, AVD `Medium_Phone_API_37.0`, first-frame capture at 1280×720.
- All 22 GLB source files matched `assets/models/SHA256SUMS`. Exact APK contains **0** GLBs; native renderer uses procedural geometry. Do not call it the approved rigged-art build.

## Tests and observations
- `./gradlew testDebugUnitTest assembleDebug --console=plain --no-daemon --no-configuration-cache`: **PASS**, 43 tasks; **28/28** JVM unit tests passed (0 failures/errors/skips). This is exact source parent, with no application-source modifications.
- `python3 scripts/check_release_identity.py --profile debug`: PASS.
- `python3 scripts/check_release_identity.py --profile release`: **BLOCKED**, sample `com.example.myapplication` application ID and no release signing config.
- APK signature verification: v2 **Android Debug** signer only; no release signing established.
- Existing first-frame instrumentation test produced the real screenshot `w1-1-1280x720-real-emulator.png`, 1280×720 PNG, SHA-256 `afeccb768fd0e10aae6fe7039e9abc126f7fc71c8b69fcdca03d172c2e31388c`. It shows W1-1 native 3D diorama + Compose controls. It does not depict the imported GLB rig; it does not certify complete gameplay.
- Existing W1-1 visual instrumentation test first passed and produced the PNG. Then the complete `connectedDebugAndroidTest` **PASSED: 8/8 tests, 0 errors, 0 failures, 0 skips**, exact aggregate JUnit `app/build/outputs/androidTest-results/connected/debug/TEST-Medium_Phone_API_37.0(AVD) - 17.xml`; 68 Gradle tasks (1 executed, 67 up-to-date).
- Full suite cases covered native screen navigation (hub/city/shop), boss/stage touch controls, 2D/3D display switching, repo save reload, background/foreground lifecycle, audio engine release, Android context, W1-1 GL first-frame visual and HUD geometry. Coverage does **not** prove a full campaign or native GLB rendering.
- QA runner exit: **0**. After exit, observed emulator `wm size` only `Physical size: 1080x2400` and `wm density` only `Physical density: 420`, proving test-specific size and density overrides were removed.
- Final device screenshot `reports/android-emulator/w1-1-device-capture.png` SHA-256 `d39783a690dd53a43bebab951b8a75ebe86070fbdc85afe6cbed4b9fab7de3c8`, still a native 1280×720 PNG. Screenshots are evidence of rendered pixels, not frame pacing or approved 3D master models.
- Diagnostics limitation: `reports/android-emulator/diorama-gl-logcat.txt` was empty when captured after the aggregate suite; JUnit and screenshots are available, but post-suite renderer diagnostic log was **not** retained.
- Physical Android / Android 26 / iOS / gameplay performance / 3D GLB loader / 3D skinned animation / signing / store readiness: **NOT QUALIFIED**.

## QA runner integrity change (isolated branch)
`scripts/ci-run-emulator-qa.sh` records existing emulator display size/density overrides and restores them on every exit; previously it left the test viewport in force. Its closing platform claim now reads the actual API level from `android-api-level.txt` instead of printing a hardcoded API 35. `bash -n` and `git diff --check` pass. The full runner outcome is recorded separately after completion. Source/rigged models/canon were not modified.

## Additional QA hardening after runtime proof
- Standalone `scripts/verify_android_qa_png.py` now parses actual PNG CRC-verified chunks, zlib-decodes/unfilters 8-bit RGB/RGBA pixels, enforces captured dimensions, and rejects flat images (less than 8 distinct sampled colors).
- Against preserved **real** 1280×720 screenshot: `PNG_PIXELS_VERIFIED`, 621 sampled RGB colors; against a deliberately wrong 960×540 expected viewport: rejected.
- `bash scripts/test-ci-run-emulator-qa.sh`: **8/8 PASS**, purely isolated mock ADB/Gradle + simulated valid/blank/corrupt/wrong-size PNG fixtures, covering successful capture, failing Gradle, missing capture, wrong API, blank pixels, dimensions, corruption, and restoration of existing AVD overrides. Mock images are NOT gameplay evidence.
- The repo's API 35 emulator workflow now includes this isolated harness before spawning the emulator; **hosted CI for this new commit has not yet been run**. The verified real API 37 screenshot and 8/8 real instrumentation results were obtained on the parent source with the previous runner; the enhanced PNG verifier was independently run on that preserved screenshot.

## Next release gates
- Resolve the 6 Khronos skin-weight errors in the master GLBs, review and approve the actual regenerated assets, then wire an actual GLB reader and GLES-compatible skinning into the Android renderer. Test exact model frames and interactions on the emulator and device.
- Qualify native controller motion, collisions, combat damage, progression persistence and background/restore; verify representative screen evidence and performance across supported device classes.
- Replace placeholder release identity only after owner-approved final package ID, configure authorized production signing, and run the store compliance gate. Do not merge or publish based on this debug report.
