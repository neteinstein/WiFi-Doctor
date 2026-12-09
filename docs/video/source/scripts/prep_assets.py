#!/usr/bin/env python3
"""Builds the launch video's assets from the Roborazzi goldens (dark theme).

Scales each screen to the 396 px phone in the video, and splits the device list into one strip per
row so the rows can appear one by one. Writes to ../assets next to index.html.
Requires Pillow and NumPy: `pip install pillow numpy`.
"""
from pathlib import Path
import shutil

import numpy as np
from PIL import Image

HERE = Path(__file__).resolve().parent
SOURCE = HERE.parent
REPO = next(p for p in SOURCE.parents if (p / "settings.gradle.kts").exists())
OUT = SOURCE / "assets"
WIDTH = 396
SCALE = WIDTH / 824  # goldens are 824 px wide

SCREENS = {
    "dashboard_dark": "dashboard",
    "my_networks_dark": "mynetworks",
    "tracker_connected_dark": "tracker",
    "tracker_bluetooth_dark": "tracker",
    "devices_dark": "devices",
}
# Device rows on the devices golden: the first starts at y 516 (mid-gap), one every 176 px.
ROW_TOP, ROW_PITCH, ROWS = 516, 176, 9


def scaled(image: Image.Image) -> Image.Image:
    return image.resize((WIDTH, round(image.height * SCALE)), Image.Resampling.LANCZOS)


def main() -> None:
    OUT.mkdir(exist_ok=True)
    for name, module in SCREENS.items():
        golden = Image.open(REPO / "feature" / module / "src" / "test" / "screenshots" / f"{name}.png").convert("RGB")
        scaled(golden).save(OUT / f"{name}.png")
        if name == "devices_dark":
            pixels = np.asarray(golden).copy()
            bottom = ROW_TOP + ROW_PITCH * ROWS
            pixels[ROW_TOP:bottom, :, :] = pixels[ROW_TOP:bottom, 4:5, :]  # page background behind the rows
            scaled(Image.fromarray(pixels)).save(OUT / "devices_base.png")
            full = scaled(golden)
            for i in range(ROWS):
                y0 = round((ROW_TOP + ROW_PITCH * i) * SCALE)
                y1 = round((ROW_TOP + ROW_PITCH * (i + 1)) * SCALE)
                full.crop((0, y0, WIDTH, y1)).save(OUT / f"devices_row{i}.png")
    shutil.copy(REPO / "docs" / "icon.svg", OUT / "icon.svg")
    print(f"assets written to {OUT}")


if __name__ == "__main__":
    main()
