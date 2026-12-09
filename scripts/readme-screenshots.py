#!/usr/bin/env python3
"""Crops the Roborazzi goldens into the phone- and tablet-sized images the README shows.

The goldens capture each screen's whole scrollable height (up to 4000 px), which is too tall for a
README, so this keeps the top of each one, at a phone's 9:20 aspect ratio, and scales it down. Run it after
re-recording screenshots (`./gradlew recordRoborazziDebug`) and commit docs/images/.

Requires Pillow: `pip install pillow`.
"""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "docs" / "images"
PHONE_ASPECT = 20 / 9
TABLET_HEIGHT = 1200
# Scaled down to keep the repository light: the README shows phones 250 px wide, tablets 760 px; WebP
# keeps the gradients smooth at a fraction of a PNG's size.
PHONE_WIDTH = 540
TABLET_WIDTH = 1280

# (module, golden name without .png)
SCREENS = [
    ("dashboard", "dashboard_light"),
    ("dashboard", "dashboard_dark"),
    ("dashboard", "dashboard_tablet_light"),
    ("devices", "devices_light"),
    ("devices", "devices_scanning_dark"),
    ("tracker", "tracker_picker_light"),
    ("tracker", "tracker_connected_light"),
    ("tracker", "tracker_bluetooth_dark"),
    ("tracker", "tracker_bluetooth_picker_light"),
    ("signal", "signal_meter_light"),
    ("survey", "survey_heatmap_light"),
    ("signal", "interference_result_dark"),
    ("networks", "network_detail_connected_light"),
    ("networks", "scan_log_light"),
    ("survey", "survey_simulation_dark"),
    ("networks", "networks_light"),
    ("networks", "network_detail_owned_light"),
    ("mynetworks", "my_networks_light"),
    ("settings", "settings_dark"),
    ("router", "router_connected_light"),
    ("router", "router_wrong_password_dark"),
]


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    for module, name in SCREENS:
        golden = ROOT / "feature" / module / "src" / "test" / "screenshots" / f"{name}.png"
        with Image.open(golden) as image:
            width, height = image.size
            tablet = "tablet" in name
            crop = TABLET_HEIGHT if tablet else round(width * PHONE_ASPECT)
            cropped = image.crop((0, 0, width, min(height, crop)))
            target = TABLET_WIDTH if tablet else PHONE_WIDTH
            scaled = cropped.resize((target, round(cropped.height * target / width)), Image.Resampling.LANCZOS)
            scaled.save(OUT / f"{name}.webp", quality=88, method=6)
        print(f"docs/images/{name}.webp")


if __name__ == "__main__":
    main()
