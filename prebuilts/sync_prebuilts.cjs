const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const rootDir = path.join(__dirname, '..');
const prebuiltsDir = __dirname;
const buildPluginsPath = path.join(rootDir, 'build', 'plugins.json');
const prebuiltsJsonPath = path.join(prebuiltsDir, 'prebuilts.json');

if (!fs.existsSync(buildPluginsPath)) {
  console.error('Error: build/plugins.json not found! Run ./gradlew makePluginsJson first.');
  process.exit(1);
}

const builtPlugins = JSON.parse(fs.readFileSync(buildPluginsPath, 'utf8').replace(/^\uFEFF/, ''));
const existingPrebuilts = fs.existsSync(prebuiltsJsonPath)
  ? JSON.parse(fs.readFileSync(prebuiltsJsonPath, 'utf8').replace(/^\uFEFF/, ''))
  : [];

const mergedMap = new Map();
for (const entry of existingPrebuilts) {
  const key = entry.internalName || entry.name;
  if (key) mergedMap.set(key, entry);
}

let copied = 0;
for (const item of builtPlugins) {
  const key = item.internalName || item.name;
  if (!key) continue;

  const builtCs3 = path.join(rootDir, key, 'build', `${key}.cs3`);
  const destCs3 = path.join(prebuiltsDir, `${key}.cs3`);

  if (fs.existsSync(builtCs3)) {
    fs.copyFileSync(builtCs3, destCs3);
    const buf = fs.readFileSync(destCs3);
    item.fileSize = buf.length;
    item.fileHash = 'sha256-' + crypto.createHash('sha256').update(buf).digest('hex');
    copied++;
  } else if (fs.existsSync(destCs3)) {
    const buf = fs.readFileSync(destCs3);
    item.fileSize = buf.length;
    item.fileHash = 'sha256-' + crypto.createHash('sha256').update(buf).digest('hex');
  }

  mergedMap.set(key, item);
}

const outList = Array.from(mergedMap.values()).sort((a, b) =>
  String(a.internalName || a.name).localeCompare(String(b.internalName || b.name))
);

fs.writeFileSync(prebuiltsJsonPath, JSON.stringify(outList, null, 2) + '\n', 'utf8');
console.log(`Synced ${copied} built .cs3 files into prebuilts/ (${outList.length} total entries in prebuilts.json)`);
