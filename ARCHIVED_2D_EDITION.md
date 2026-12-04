# Archived 2D Edition — Bob's Bunny: Carrot City

**Archive date:** 2026-12-03  
**Source branch:** `fix/mobile-touch-layout-20261203`  
**Exact source snapshot:** `0f3a5b8d6c9a8b4c04521e56067b524462098823`  
**Archive branch:** `archive/bobs-bunny-2d-legacy-20261203`  
**Status:** Retained legacy reference; **not the approved production 3D visual baseline**.

## Preservation contract

This branch preserves the existing desktop/HTML Canvas 2D presentation and its tested backend, save protection, cross-origin security hardening, responsive mobile layout, and input controls as an intact historical snapshot. Do not rewrite history, delete original assets, or use this edition's gameplay screenshots to grade the separate 3D presentation. This document is archival metadata only; it does not certify signing, app-store approval, or complete gameplay.

The 3D work remains separate and unmodified:
- `feat/master-3d-meshing-rigging-villains-worlds-20261129` — rigged GLB hero/villain assets, ten world meshes, WebGL2 3D studio and validator; must be independently inspected and qualified.
- `feat/bobs-bunny-3d-diorama` — native Android GLES3 diorama candidate and QA; final art/model approval remains open.

Do not merge the archive branch into those branches; forward-port qualified bug fixes selectively after comparison and tests.

## Evidence lineage (as of archive)

- Legacy mobile/right/jump/dash and six responsive widths: [Windows run #47256246390](https://github.com/Bboy9090/Bobs-Bunny-Carrot-City/actions/runs/47256246390), with a corrected splash-hidden screenshot gate, at this source snapshot.
- Browser-origin security: [Draft PR #18](https://github.com/Bboy9090/Bobs-Bunny-Carrot-City/pull/18), included in this snapshot through ancestry.
- Mobile 2D candidate: [Draft PR #19](https://github.com/Bboy9090/Bobs-Bunny-Carrot-City/pull/19), retained separately without merging or publishing.

## Branch scope

This is a non-destructive Git archive branch containing the **candidate 2D edition**, not an exported signed application or an offline binary backup. The original branch, main, existing open PRs, original artwork, game saves, 3D meshes and all rigged-character branches are deliberately unchanged. Git branch references are mutable; this document records the source SHA for audit reproducibility.
