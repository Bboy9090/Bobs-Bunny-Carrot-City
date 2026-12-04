"""Exact packaged Windows EXE -> Microsoft Edge mobile layout and real touch events.

No fake game state, no profile funding. Touch is sent through Chrome DevTools
Input.dispatchTouchEvent to the shipped UI served by the actual EXE backend.
This qualifies browser input, not an embedded WebView or a physical phone.
"""
from __future__ import annotations

import json
import os
from pathlib import Path
import sys
import tempfile

from qualify_windows_packaged_ui_purchase import _launch
from qualify_windows_packaged_save_restart import _stop_owned_processes


def dimensions(page) -> dict:
    return page.evaluate("""() => ({
      viewport: innerWidth,
      documentWidth: document.documentElement.scrollWidth,
      bodyWidth: document.body.scrollWidth,
      headerWidth: Math.round(document.querySelector('header').getBoundingClientRect().width),
      canvasWidth: Math.round(document.querySelector('#gameCanvas').getBoundingClientRect().width),
      touchVisible: [...document.querySelectorAll('.mobile-control')].filter(x => x.getClientRects().length).length
    })""")


def touch(session, locator, ident: int, start: bool) -> None:
    if start:
        box = locator.bounding_box()
        if not box:
            raise RuntimeError(f"Touch action {ident} is not visible")
        if box["width"] < 40 or box["height"] < 40:
            raise RuntimeError(f"Touch target too small: {box}")
        session.send("Input.dispatchTouchEvent", {
            "type": "touchStart",
            "touchPoints": [{
                "x": box["x"] + box["width"] / 2,
                "y": box["y"] + box["height"] / 2,
                "id": ident, "radiusX": 4, "radiusY": 4, "force": 1,
            }],
        })
    else:
        session.send("Input.dispatchTouchEvent", {
            "type": "touchEnd", "touchPoints": [],
        })


def qualify(exe: Path, evidence: Path) -> None:
    if sys.platform != "win32":
        raise RuntimeError("This exact-artifact regression requires Windows")
    from playwright.sync_api import sync_playwright, expect

    evidence.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="bobs-mobile-qa-") as scratch:
        appdata = Path(scratch) / "Roaming"
        appdata.mkdir()
        process, port = _launch(exe, appdata)
        try:
            with sync_playwright() as playwright:
                browser = playwright.chromium.launch(channel="msedge", headless=True)
                try:
                    ctx = browser.new_context(
                        viewport={"width": 390, "height": 844},
                        screen={"width": 390, "height": 844},
                        is_mobile=True, has_touch=True, device_scale_factor=1,
                    )
                    page = ctx.new_page()
                    errors = []
                    page.on("pageerror", lambda error: errors.append(str(error)))
                    page.goto(f"http://127.0.0.1:{port}/", wait_until="domcontentloaded")
                    page.wait_for_function(
                        "typeof saveReady !== 'undefined' && saveReady && typeof player !== 'undefined' && !!player",
                        timeout=20000,
                    )
                    # A captured 'gameplay' image must not still be the splash.
                    # This is a release-evidence integrity gate, not a visual assumption.
                    page.wait_for_function(
                        """() => {
                          const splash = document.getElementById('splash');
                          return splash && splash.classList.contains('hide')
                            && getComputedStyle(splash).visibility === 'hidden';
                        }""",
                        timeout=20000,
                    )
                    if page.locator("#splash").is_visible():
                        raise RuntimeError("Cannot label a visible splash screen as gameplay")
                    print("PACKAGED_SPLASH_FINISHED_BEFORE_GAMEPLAY_CAPTURE_PASS")
                    for width, height in [(320,568), (375,667), (390,844), (768,900), (1024,768), (1280,900)]:
                        page.set_viewport_size({"width": width, "height": height})
                        page.wait_for_timeout(200)
                        layout = dimensions(page)
                        if layout["viewport"] != width:
                            raise RuntimeError(f"Viewport misconfigured: {layout}")
                        if layout["documentWidth"] > width + 1 or layout["bodyWidth"] > width + 1:
                            raise RuntimeError(f"Horizontal overflow at {width}: {layout}")
                        if layout["headerWidth"] > width + 1 or layout["canvasWidth"] > width + 1:
                            raise RuntimeError(f"Header or game canvas overflows at {width}: {layout}")
                        if width < 1200 and layout["touchVisible"] != 5:
                            raise RuntimeError(f"Missing visible touch buttons at {width}: {layout}")
                        if width >= 1200 and layout["touchVisible"] != 0:
                            raise RuntimeError(f"Touch controls leaked into desktop at {width}: {layout}")
                        if width in {390, 1280}:
                            page.screenshot(path=str(evidence / f"bobs-{width}-gameplay.png"))
                        print(f"PACKAGED_LAYOUT_NO_OVERFLOW_{width}_PASS")

                    page.set_viewport_size({"width": 390, "height": 844})
                    page.wait_for_timeout(550)
                    session = ctx.new_cdp_session(page)
                    page.wait_for_function("player.onGround && !stageDone", timeout=8000)
                    x_before = page.evaluate("player.x")
                    right = page.locator('[data-mobile-action="right"]')
                    touch(session, right, 1, True)
                    page.wait_for_timeout(500)
                    x_after = page.evaluate("player.x")
                    if not x_after > x_before + 25:
                        raise RuntimeError(f"Touch move did not move player: x {x_before}->{x_after}")
                    if right.get_attribute("aria-pressed") != "true":
                        raise RuntimeError("Right button did not reflect active touch")
                    page.screenshot(path=str(evidence / "bobs-390-touch-move.png"))
                    touch(session, right, 1, False)
                    page.wait_for_timeout(100)
                    if page.evaluate("heldActions.right.has('TouchRight')"):
                        raise RuntimeError("Right touch remained stuck after release")
                    print(f"PACKAGED_ACTUAL_TOUCH_MOVE_PASS x={x_before:.1f}->{x_after:.1f}")
                    print("PACKAGED_TOUCH_RELEASE_PASS")

                    # Deterministic pointer-ownership regression in the real served UI.
                    # Synthetic DOM pointer events here are not physical multitouch evidence.
                    ownership = page.evaluate("""() => {
                      const button = document.querySelector('[data-mobile-action="right"]');
                      const emit = (type, id) => button.dispatchEvent(new PointerEvent(type, {
                        pointerId: id, pointerType: 'touch', bubbles: true, cancelable: true
                      }));
                      const active = () => heldActions.right.has('TouchRight')
                        && button.getAttribute('aria-pressed') === 'true';
                      emit('pointerdown', 71);
                      emit('pointerdown', 72);
                      const both = active() && mobilePointerCodes.size === 2;
                      emit('pointerup', 71);
                      const one = active() && mobilePointerCodes.size === 1;
                      emit('pointercancel', 72);
                      const none = !heldActions.right.has('TouchRight')
                        && button.getAttribute('aria-pressed') === 'false'
                        && mobilePointerCodes.size === 0;
                      return {both, one, none};
                    }""")
                    if not all(ownership.values()):
                        raise RuntimeError(f"Shared touch ownership regression: {ownership}")
                    print("PACKAGED_DOM_SHARED_POINTER_OWNERSHIP_PASS")

                    page.get_by_role("button", name="Restart (R)").click()
                    page.wait_for_function("player.onGround && !stageDone", timeout=8000)
                    jump = page.locator('[data-mobile-action="jump"]')
                    y_before = page.evaluate("player.y")
                    touch(session, jump, 2, True)
                    page.wait_for_timeout(140)
                    y_after = page.evaluate("player.y")
                    airborne = page.evaluate("!player.onGround")
                    touch(session, jump, 2, False)
                    if not airborne or y_after >= y_before - 8:
                        raise RuntimeError(f"Touch jump did not leave ground: {y_before}->{y_after}, airborne={airborne}")
                    print(f"PACKAGED_ACTUAL_TOUCH_JUMP_PASS y={y_before:.1f}->{y_after:.1f}")

                    dash = page.locator('[data-mobile-action="dash"]')
                    page.wait_for_timeout(180)
                    touch(session, dash, 3, True)
                    page.wait_for_timeout(40)
                    dash_ticks = page.evaluate("player.dashTimer")
                    touch(session, dash, 3, False)
                    if not dash_ticks > 0:
                        raise RuntimeError(f"Touch dash did not activate: {dash_ticks}")
                    print(f"PACKAGED_ACTUAL_TOUCH_DASH_PASS ticks={dash_ticks}")

                    page.get_by_role("button", name="Swag Shop").tap()
                    expect(page.locator("#view-swag")).to_have_class("view active")
                    page.screenshot(path=str(evidence / "bobs-390-swag-shop.png"))
                    shop_layout = dimensions(page)
                    if shop_layout["documentWidth"] > 391:
                        raise RuntimeError(f"Shop overflows on mobile: {shop_layout}")
                    print("PACKAGED_MOBILE_SHOP_VISIBLE_PASS")

                    page.get_by_role("button", name="Fox Hunt 1v3").tap()
                    expect(page.locator("#view-foxhunt")).to_have_class("view active")
                    page.screenshot(path=str(evidence / "bobs-390-foxhunt.png"))
                    if errors:
                        raise RuntimeError(f"Browser JS errors: {errors}")
                    print("PACKAGED_MOBILE_FOXHUNT_VISIBLE_PASS")
                    print("PACKAGED_MOBILE_BROWSER_TOUCH_QUALIFIED=true")
                    print("NATIVE_WEBVIEW_CLICK_VERIFIED=false")
                    print("PHYSICAL_PHONE_QUALIFIED=false")
                finally:
                    browser.close()
        finally:
            _stop_owned_processes(process)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("usage: qualify_windows_mobile_touch.py EXE evidence_dir")
    try:
        qualify(Path(sys.argv[1]).resolve(), Path(sys.argv[2]).resolve())
    except Exception as error:
        print(f"PACKAGED_MOBILE_TOUCH_FAIL: {type(error).__name__}: {error}", file=sys.stderr)
        raise SystemExit(1)
