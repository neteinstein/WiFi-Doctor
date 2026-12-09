// Renders every frame (pure function of time) straight into ffmpeg. Frame 0 is the poster frame.
// Usage: node render.js OUT.mp4 [posterTime]
const { chromium } = require('playwright');
const { spawn } = require('child_process');
const path = require('path');
const FPS = 30, DUR = 21.0, FRAMES = Math.round(FPS * DUR);
(async () => {
  const out = process.argv[2];
  const posterT = parseFloat(process.argv[3] || '4.7');
  const ff = spawn('ffmpeg', ['-hide_banner', '-loglevel', 'error', '-y', '-f', 'image2pipe', '-framerate', String(FPS), '-c:v', 'png', '-i', '-',
    '-c:v', 'libx264', '-preset', 'slow', '-crf', '14', '-pix_fmt', 'yuv420p', '-r', String(FPS), out], { stdio: ['pipe', 'inherit', 'inherit'] });
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1920, height: 1080 }, deviceScaleFactor: 1 });
  page.on('pageerror', e => console.log('pageerror:', e.message));
  await page.goto('file://' + path.resolve(__dirname, '../index.html'));
  await page.evaluate(() => window.assetsReady);
  const write = buf => new Promise(r => ff.stdin.write(buf) ? r() : ff.stdin.once('drain', r));
  for (let i = 0; i < FRAMES; i++) {
    const t = i === 0 ? posterT : i / FPS;
    await page.evaluate(t => window.renderFrame(t), t);
    const buf = await page.screenshot({ type: 'png' });
    if (i === 0) require('fs').writeFileSync(path.resolve(path.dirname(out), 'poster.png'), buf);
    await write(buf);
    if (i % 60 === 0) console.log('frame', i, '/', FRAMES);
  }
  ff.stdin.end();
  await new Promise(r => ff.on('close', r));
  await browser.close();
  console.log('done', out);
})();
