'use strict';

// 生成 Windows 图标：用 Electron 离线渲染品牌 SVG，再封装为 PNG 压缩的 .ico。
// 用法：node_modules\electron\dist\electron.exe scripts\make-icon.js

const fs = require('node:fs');
const path = require('node:path');
const { app, BrowserWindow } = require('electron');

const OUT_DIR = path.join(__dirname, '..', 'electron', 'assets');
const OUT_ICO = path.join(OUT_DIR, 'icon.ico');
const OUT_PNG = path.join(OUT_DIR, 'icon.png');
const SVG_PATH = path.join(__dirname, '..', 'renderer', 'assets', 'mark.svg');

app.whenReady().then(async () => {
  const svg = fs.readFileSync(SVG_PATH, 'utf8').replace(/<\?xml[^>]*\?>/g, '').trim();
  const html = `<!doctype html><html><head><meta charset="utf-8"><style>
    html,body{margin:0;width:256px;height:256px;background:transparent;overflow:hidden}
    .icon{width:256px;height:256px;border-radius:58px;display:flex;align-items:center;justify-content:center;
      background:radial-gradient(120% 120% at 22% 8%, #3f86ff 0%, #1f5bd6 46%, #0a2f86 100%);
      box-shadow:inset 0 0 0 1px rgba(255,255,255,.22);}
    svg{width:176px;height:166px;filter:drop-shadow(0 6px 14px rgba(0,10,40,.35))}
    svg path{fill:#ffffff}
  </style></head><body><div class="icon">${svg}</div></body></html>`;

  const win = new BrowserWindow({
    width: 256,
    height: 256,
    show: false,
    frame: false,
    transparent: true,
    backgroundColor: '#00000000',
    webPreferences: { offscreen: true },
  });
  await win.loadURL(`data:text/html;charset=utf-8,${encodeURIComponent(html)}`);
  await new Promise((resolve) => setTimeout(resolve, 300));
  const image = await win.webContents.capturePage({ x: 0, y: 0, width: 256, height: 256 });
  const png = image.toPNG();
  fs.mkdirSync(OUT_DIR, { recursive: true });
  fs.writeFileSync(OUT_PNG, png);

  const header = Buffer.alloc(6);
  header.writeUInt16LE(0, 0);
  header.writeUInt16LE(1, 2);
  header.writeUInt16LE(1, 4);
  const entry = Buffer.alloc(16);
  entry[0] = 0;
  entry[1] = 0;
  entry[2] = 0;
  entry[3] = 0;
  entry.writeUInt16LE(1, 4);
  entry.writeUInt16LE(32, 6);
  entry.writeUInt32LE(png.length, 8);
  entry.writeUInt32LE(22, 12);
  fs.writeFileSync(OUT_ICO, Buffer.concat([header, entry, png]));
  console.log(`Generated ${OUT_ICO} (${png.length} bytes PNG)`);
  app.quit();
});
