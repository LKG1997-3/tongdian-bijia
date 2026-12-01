// Downloads JDK + Gradle into .toolchain using Node's TLS stack (schannel is blocked in this sandbox).
import https from 'node:https';
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const TC = path.join(ROOT, '.toolchain');
fs.mkdirSync(TC, { recursive: true });

function fetchTo(url, dest, redirects = 0) {
  return new Promise((resolve, reject) => {
    if (redirects > 12) return reject(new Error('too many redirects: ' + url));
    const mod = url.startsWith('https:') ? https : http;
    const req = mod.get(url, { headers: { 'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64)' } }, (res) => {
      if (res.statusCode >= 300 && res.statusCode < 400 && res.headers.location) {
        res.resume();
        const next = new URL(res.headers.location, url).toString();
        return resolve(fetchTo(next, dest, redirects + 1));
      }
      if (res.statusCode !== 200) {
        res.resume();
        return reject(new Error('HTTP ' + res.statusCode + ' ' + url));
      }
      const total = Number(res.headers['content-length'] || 0);
      let got = 0;
      let lastLog = 0;
      const out = fs.createWriteStream(dest);
      res.on('data', (c) => {
        got += c.length;
        const now = Date.now();
        if (now - lastLog > 3000) {
          lastLog = now;
          console.log(`  ${(got / 1048576).toFixed(1)} / ${(total / 1048576).toFixed(1)} MB`);
        }
      });
      res.on('error', reject);
      res.pipe(out);
      out.on('finish', () => out.close(() => resolve({ size: got })));
      out.on('error', reject);
    });
    req.on('error', reject);
    req.setTimeout(90000, () => req.destroy(new Error('timeout')));
  });
}

async function tryAll(name, candidates, dest, minBytes) {
  if (fs.existsSync(dest) && fs.statSync(dest).size > minBytes) {
    console.log(`${name}: already present (${(fs.statSync(dest).size / 1048576).toFixed(1)} MB)`);
    return dest;
  }
  for (const url of candidates) {
    try {
      console.log(`${name}: trying ${url}`);
      await fetchTo(url, dest + '.part');
      const st = fs.statSync(dest + '.part');
      if (st.size < minBytes) throw new Error('too small: ' + st.size);
      fs.renameSync(dest + '.part', dest);
      console.log(`${name}: OK ${(st.size / 1048576).toFixed(1)} MB`);
      return dest;
    } catch (e) {
      console.log(`${name}: FAILED (${e.message})`);
      try { fs.rmSync(dest + '.part', { force: true }); } catch {}
    }
  }
  throw new Error(name + ': all sources failed');
}

function unzip(zip, dest) {
  fs.mkdirSync(dest, { recursive: true });
  const r = spawnSync('tar', ['-xf', zip, '-C', dest], { stdio: 'inherit' });
  if (r.status !== 0) throw new Error('tar extract failed: ' + zip);
}

const JDK_ZIP = path.join(TC, 'jdk21.zip');
const GRADLE_ZIP = path.join(TC, 'gradle-8.9-bin.zip');

await tryAll('JDK 21', [
  'https://api.adoptium.net/v3/binary/latest/21/ga/windows/x64/jdk/hotspot/normal/eclipse?project=jdk',
  'https://mirrors.tuna.tsinghua.edu.cn/Adoptium/21/jdk/x64/windows/OpenJDK21U-jdk_x64_windows_hotspot_21.0.5_11.zip',
], JDK_ZIP, 120 * 1048576);

await tryAll('Gradle 8.9', [
  'https://services.gradle.org/distributions/gradle-8.9-bin.zip',
  'https://mirrors.cloud.tencent.com/gradle/gradle-8.9-bin.zip',
  'https://mirrors.aliyun.com/gradle/gradle-8.9-bin.zip',
], GRADLE_ZIP, 80 * 1048576);

const jdkDir = path.join(TC, 'jdk-21');
if (!fs.existsSync(path.join(jdkDir, 'bin', 'java.exe'))) {
  console.log('extracting JDK...');
  const tmp = path.join(TC, 'jdk-extract');
  fs.rmSync(tmp, { recursive: true, force: true });
  unzip(JDK_ZIP, tmp);
  const entries = fs.readdirSync(tmp).filter((n) => n.startsWith('jdk-'));
  if (!entries.length) throw new Error('JDK folder not found after extract');
  fs.renameSync(path.join(tmp, entries[0]), jdkDir);
  fs.rmSync(tmp, { recursive: true, force: true });
}

const gradleDir = path.join(TC, 'gradle');
if (!fs.existsSync(path.join(gradleDir, 'bin', 'gradle.bat'))) {
  console.log('extracting Gradle...');
  const tmp = path.join(TC, 'gradle-extract');
  fs.rmSync(tmp, { recursive: true, force: true });
  unzip(GRADLE_ZIP, tmp);
  const entries = fs.readdirSync(tmp).filter((n) => n.startsWith('gradle-'));
  if (!entries.length) throw new Error('Gradle folder not found after extract');
  fs.renameSync(path.join(tmp, entries[0]), gradleDir);
  fs.rmSync(tmp, { recursive: true, force: true });
}

console.log('TOOLCHAIN_OK');
