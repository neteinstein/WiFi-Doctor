// Usage: node stills.js <outdir> t1 t2 ...
const { chromium } = require('playwright');
const path = require('path');
(async () => {
  const [outdir, ...times] = process.argv.slice(2);
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1920, height: 1080 }, deviceScaleFactor: 1 });
  page.on('console', m => { if (m.type() === 'error') console.log('console:', m.text()); });
  page.on('pageerror', e => console.log('pageerror:', e.message));
  await page.goto('file://' + path.resolve(__dirname, '../index.html'));
  await page.evaluate(() => window.assetsReady);
  for (const t of times) {
    await page.evaluate(t => window.renderFrame(t), parseFloat(t));
    await page.screenshot({ path: path.join(outdir, `t${parseFloat(t).toFixed(2)}.png`) });
  }
  await browser.close();
})();
