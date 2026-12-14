// Erzeugt die druckbare Anleitung (PDF) aus der In-App-Hilfe.
// Aufruf: node tools/anleitung-pdf.js <Ziel.pdf> [Version]
// Nutzt "playwright" (falls installiert) oder "playwright-core" mit dem Chrome aus $CHROME.
const path = require('path');
let pw; try { pw = require('playwright'); } catch { pw = require('playwright-core'); }
const [out = 'docs/Bauchgefuehl-Anleitung.pdf', version = ''] = process.argv.slice(2);
const src = 'file://' + path.resolve(__dirname, '../app/src/main/assets/hilfe/index.html');
(async () => {
  const b = await pw.chromium.launch(process.env.CHROME ? { executablePath: process.env.CHROME } : {});
  const p = await b.newPage();
  await p.goto(src, { waitUntil: 'load' });
  const v = version ? ' ' + version : '';
  await p.pdf({ path: out, format: 'A4', printBackground: true, displayHeaderFooter: true,
    headerTemplate: '<span></span>',
    footerTemplate: `<div style="font-size:8pt;width:100%;text-align:center;color:#000">Bauchgefühl${v} – Anleitung · Seite <span class="pageNumber"></span> von <span class="totalPages"></span></div>`,
    margin: { top: '16mm', bottom: '18mm', left: '14mm', right: '14mm' } });
  await b.close();
  console.log('PDF geschrieben:', out);
})().catch(e => { console.error(e); process.exit(1); });
