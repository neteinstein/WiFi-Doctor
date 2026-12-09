# Launch video source

`docs/video/wifi-doctor.mp4` (21 s, 1920×1080, 30 fps, with music) and its animated preview
`docs/video/wifi-doctor.webp` were made with [/brag](https://github.com/latent-spaces/brag). This folder
rebuilds them.

- `index.html`: the whole video as one page, every frame a pure function of time (`renderFrame(t)`).
  The phones show the dark-theme Roborazzi goldens from `feature/*/src/test/screenshots/`; the
  spectrum chart is redrawn from `core/ui/.../SpectrumDrawing.kt` (same hill shape, per-BSSID colours
  and spring) with the networks from `SampleNetworks`. Every network, address and device is sample data.
- `scripts/prep_assets.py`: scales the goldens to the phone and splits the device list into rows
  (writes `assets/`, which is not committed).
- `scripts/music.py`: the soundtrack, synthesised with NumPy: 120 BPM in A major, with the effects
  on the same beat grid and in the same key.
- `scripts/stills.js`: screenshots chosen times, to check scenes before a full render.
- `scripts/render.js`: renders all 630 frames through Playwright into ffmpeg; frame 0 is the poster.
- `brag-plan.md`: the storyboard.

Rebuild (needs Python with Pillow and NumPy, Node with Playwright and Chromium, and ffmpeg):

```bash
cd docs/video/source
python3 scripts/prep_assets.py
python3 scripts/music.py music.wav
node scripts/render.js video.mp4 4.7
ffmpeg -i video.mp4 -i music.wav -af volume=-4.5dB -c:v libx264 -preset slow -crf 22 -pix_fmt yuv420p \
  -c:a aac -b:a 160k -movflags +faststart -shortest ../wifi-doctor.mp4
ffmpeg -i ../wifi-doctor.mp4 -vf "fps=12,scale=860:-1:flags=lanczos" -c:v libwebp_anim -quality 70 \
  -compression_level 6 -loop 0 -an ../wifi-doctor.webp
```

When a screen in the video changes, re-record the goldens first (`./gradlew recordRoborazziDebug`).
