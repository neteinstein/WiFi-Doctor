#!/usr/bin/env python3
"""Checks store-listing/ against Google Play's limits before anything is pasted or uploaded.

Text: title <= 30, short description <= 80, full description <= 4000, release notes <= 500 characters,
per locale under text/. Graphics: icon 512x512 32-bit PNG, feature graphic 1024x500 without alpha.
Screenshots: 2-8 per type, PNG without alpha, each side 320-3840 px for phones (1080-7680 for
tablets), aspect ratio no longer than 2:1, and 9:16 or 16:9 as Play recommends.
Exits non-zero on any failure. Requires Pillow for the image checks: `pip install pillow`.

    python3 store-listing/scripts/check_listing.py
"""
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TEXT_LIMITS = {"title.txt": 30, "short_description.txt": 80, "full_description.txt": 4000, "release_notes.txt": 500}
SCREENSHOT_TYPES = {"phone": (320, 3840), "sevenInchTablet": (1080, 7680), "tenInchTablet": (1080, 7680)}

failures = []


def check(ok, message):
    print(("OK    " if ok else "FAIL  ") + message)
    if not ok:
        failures.append(message)


def check_text():
    for locale in sorted(p for p in (ROOT / "text").iterdir() if p.is_dir()):
        for name, limit in TEXT_LIMITS.items():
            path = locale / name
            if not path.exists():
                check(False, f"text/{locale.name}/{name}: missing")
                continue
            n = len(path.read_text(encoding="utf-8").rstrip("\n"))
            check(0 < n <= limit, f"text/{locale.name}/{name}: {n}/{limit}")


def check_images():
    try:
        from PIL import Image
    except ImportError:
        check(False, "Pillow is not installed: pip install pillow")
        return
    icon = ROOT / "graphics" / "icon-512.png"
    with Image.open(icon) as im:
        check(im.format == "PNG" and im.size == (512, 512) and im.mode == "RGBA",
              f"graphics/icon-512.png: {im.size[0]}x{im.size[1]} {im.mode} (512x512 RGBA)")
    feature = ROOT / "graphics" / "feature-graphic-1024x500.png"
    with Image.open(feature) as im:
        check(im.size == (1024, 500) and im.mode == "RGB",
              f"graphics/feature-graphic-1024x500.png: {im.size[0]}x{im.size[1]} {im.mode} (1024x500 RGB)")
    for kind, (low, high) in SCREENSHOT_TYPES.items():
        shots = sorted((ROOT / "screenshots" / kind).glob("*.png"))
        check(2 <= len(shots) <= 8, f"screenshots/{kind}: {len(shots)} images (2-8)")
        for shot in shots:
            with Image.open(shot) as im:
                w, h = im.size
                ratio = max(w, h) / min(w, h)
                ok = (im.mode == "RGB" and low <= min(w, h) and max(w, h) <= high
                      and ratio <= 2 and abs(ratio - 16 / 9) < 0.01)
                check(ok, f"screenshots/{kind}/{shot.name}: {w}x{h} {im.mode}")


check_text()
check_images()
if failures:
    print(f"\n{len(failures)} check(s) failed", file=sys.stderr)
    sys.exit(1)
print("\nEverything is within Google Play's limits.")
