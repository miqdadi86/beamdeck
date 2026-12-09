#!/usr/bin/env python3
"""Browser smoke test for web/tv.html.

Starts tools/mock_hub.py, pairs through the PIN screen, waits for playback and
screen mirroring, captures screenshots into docs/screenshots and fails if the
page logs a JavaScript error.
"""

from __future__ import annotations

import subprocess
import sys
import time
from pathlib import Path

from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parent.parent
SHOTS = ROOT / "docs" / "screenshots"
SHOTS.mkdir(parents=True, exist_ok=True)

URL = "http://127.0.0.1:8765/tv?hub=ws://127.0.0.1:8766"
PIN = "418302"


def main() -> int:
    hub = subprocess.Popen(
        [sys.executable, str(ROOT / "tools" / "mock_hub.py"), "--pin", PIN],
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
    )
    errors: list[str] = []

    try:
        time.sleep(3)
        with sync_playwright() as playwright:
            browser = playwright.chromium.launch(
                executable_path="/usr/bin/chromium",
                args=["--autoplay-policy=no-user-gesture-required", "--no-sandbox"],
            )
            page = browser.new_page(viewport={"width": 1280, "height": 720}, locale="ar")
            page.on("pageerror", lambda exc: errors.append(f"pageerror: {exc}"))
            page.on("console", lambda msg: errors.append(f"console: {msg.text}") if msg.type == "error" else None)

            page.goto(URL, wait_until="networkidle")
            time.sleep(1)
            page.screenshot(path=str(SHOTS / "01-pairing.png"))

            page.fill("#pin", PIN)
            page.click("#pairBtn")
            time.sleep(2)
            page.screenshot(path=str(SHOTS / "02-connected.png"))

            time.sleep(4)
            page.screenshot(path=str(SHOTS / "03-playback.png"))

            time.sleep(6)
            page.screenshot(path=str(SHOTS / "04-mirroring.png"))

            time.sleep(6)
            page.screenshot(path=str(SHOTS / "05-remote.png"))

            status = page.inner_text("#statusText")
            print("status:", status)
            browser.close()
    finally:
        hub.terminate()

    if errors:
        print("JS errors:")
        for error in errors:
            print(" -", error)
        return 1
    print("smoke test passed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
