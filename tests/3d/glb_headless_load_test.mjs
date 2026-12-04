// Headless GLB import + animation QA for Bob's Bunny: Carrot City.
// Renderer under test: three.js r160 GLTFLoader + WebGLRenderer in headless
// Chromium (Playwright, SwiftShader WebGL). This is NOT the Android GLES
// diorama renderer; it proves the GLB files import, skin and animate in a
// conformant glTF runtime. No network, no publishing.
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const repo = path.resolve(here, '../..');
const modelsDir = path.join(repo, 'assets/models');
const outDir = path.join(here, 'out');
fs.mkdirSync(outDir, { recursive: true });
const require = createRequire(import.meta.url);
const { chromium } = (() => { try { return require('playwright'); } catch { return createRequire('/usr/lib/node_modules/')('playwright'); } })();
const validator = require('gltf-validator');
const threeDir = path.join(here, 'node_modules/three');

const results = { positive: [], negative: [], failures: [] };
const fail = (msg) => { results.failures.push(msg); console.log('FAIL', msg); };
const pass = (kind, msg) => { results[kind].push(msg); console.log('PASS', msg); };

// ---------- 1. SHA256SUMS integrity (positive + negative) ----------
const sums = fs.readFileSync(path.join(modelsDir, 'SHA256SUMS'), 'utf8').trim().split('\n')
  .map((l) => { const [h, f] = l.split(/\s+/); return { h, f }; });
const sha = (b) => crypto.createHash('sha256').update(b).digest('hex');
for (const { h, f } of sums) {
  const got = sha(fs.readFileSync(path.join(modelsDir, f)));
  got === h ? pass('positive', `sha256 ${f}`) : fail(`sha256 mismatch ${f}`);
}
{
  const b = Buffer.from(fs.readFileSync(path.join(modelsDir, sums[0].f))); b[b.length - 1] ^= 0xff;
  sha(b) !== sums[0].h ? pass('negative', 'tampered byte detected by SHA256SUMS') : fail('tamper not detected');
}
if (sums.length !== 22) fail(`expected 22 GLBs in SHA256SUMS, found ${sums.length}`);

// ---------- 2. Khronos glTF-Validator ----------
const validation = {};
for (const { f } of sums) {
  const r = await validator.validateBytes(new Uint8Array(fs.readFileSync(path.join(modelsDir, f))), { maxIssues: 100000 });
  validation[f] = { errors: r.issues.numErrors, warnings: r.issues.numWarnings,
    codes: [...new Set(r.issues.messages.filter((m) => m.severity === 0).map((m) => m.code))] };
}
// Known, reported defect (do NOT alter approved art here): six rigs carry
// duplicate joint indices / non-normalized weights. Exact error counts are
// pinned so any new or changed validator error fails this test.
const KNOWN_INVALID = {
  'characters/golden24k_bobs.glb': 318, 'characters/sidekick_drone.glb': 652,
  'villains/don_foxone.glb': 212, 'villains/empress_bunzilla.glb': 318,
  'villains/great_furtini.glb': 212, 'villains/zephyr_drone_boss.glb': 652,
};
for (const [f, v] of Object.entries(validation)) {
  const known = KNOWN_INVALID[f];
  if (known === undefined) v.errors === 0 ? pass('positive', `validator 0 errors ${f}`) : fail(`validator ${f}: ${v.errors} errors ${v.codes.join(',')}`);
  else if (v.errors === known) console.log(`KNOWN-DEFECT validator ${f}: ${v.errors} errors ${v.codes.join(',')}`);
  else fail(`validator ${f}: expected known ${known} errors, got ${v.errors} (update audit)`);
}
{
  const r = await validator.validateBytes(new Uint8Array(Buffer.from('glTFnotreally')), {});
  r.issues.numErrors > 0 ? pass('negative', 'validator rejects malformed GLB bytes') : fail('validator accepted garbage');
}

// ---------- 3. Headless WebGL import + animation ----------
const browser = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
const page = await browser.newPage({ viewport: { width: 256, height: 256 } });
page.on('pageerror', (e) => fail(`pageerror ${e.message}`));
const mime = (p) => p.endsWith('.js') ? 'text/javascript' : p.endsWith('.html') ? 'text/html' : 'application/octet-stream';
await page.route('http://qa.local/**', (route) => {
  const u = new URL(route.request().url()).pathname;
  let file;
  if (u === '/') return route.fulfill({ contentType: 'text/html', body: HARNESS });
  if (u.startsWith('/three/')) file = path.join(threeDir, u.slice('/three/'.length));
  else if (u.startsWith('/models/')) file = path.join(modelsDir, u.slice('/models/'.length));
  else if (u.startsWith('/neg/')) file = path.join(outDir, u.slice('/neg/'.length));
  if (!file || !fs.existsSync(file)) return route.fulfill({ status: 404, body: 'nf' });
  return route.fulfill({ contentType: mime(file), body: fs.readFileSync(file) });
});
const HARNESS = `<!doctype html><meta charset=utf-8><body style="margin:0;background:#000">
<script type="importmap">{"imports":{"three":"/three/build/three.module.js","three/addons/":"/three/examples/jsm/"}}</script>
<script type="module">
import * as THREE from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
const W=128,H=128;
const renderer=new THREE.WebGLRenderer({antialias:false,preserveDrawingBuffer:true});
renderer.setSize(W,H); renderer.setClearColor(0x000000,1); document.body.appendChild(renderer.domElement);
const gl=renderer.getContext();
function grab(){const px=new Uint8Array(W*H*4);gl.readPixels(0,0,W,H,gl.RGBA,gl.UNSIGNED_BYTE,px);return px;}
function nonBlank(px){let n=0;for(let i=0;i<px.length;i+=4) if(px[i]|px[i+1]|px[i+2]) n++;return n;}
function diff(a,b){let n=0;for(let i=0;i<a.length;i+=4) if(Math.abs(a[i]-b[i])+Math.abs(a[i+1]-b[i+1])+Math.abs(a[i+2]-b[i+2])>24) n++;return n;}
function frame(scene,obj){
  const box=new THREE.Box3().setFromObject(obj); const c=box.getCenter(new THREE.Vector3()); const s=box.getSize(new THREE.Vector3()).length()||1;
  const cam=new THREE.PerspectiveCamera(40,1,s/100,s*10); cam.position.set(c.x+s*0.55,c.y+s*0.25,c.z+s*0.9); cam.lookAt(c); return cam;
}
window.emptyScene=()=>{const sc=new THREE.Scene();const cam=new THREE.PerspectiveCamera();renderer.render(sc,cam);return nonBlank(grab());};
window.runGlb=async (url,opts={})=>{
  const gltf=await new GLTFLoader().loadAsync(url);
  const scene=new THREE.Scene(); scene.add(new THREE.HemisphereLight(0xffffff,0x444444,2.5));
  const dl=new THREE.DirectionalLight(0xffffff,2); dl.position.set(3,5,4); scene.add(dl); scene.add(gltf.scene);
  scene.updateMatrixWorld(true); const cam=frame(scene,gltf.scene);
  let skinned=0,bones=0,morphMax=0,morphNames=[];
  gltf.scene.traverse(o=>{ if(o.isSkinnedMesh){skinned++;bones=Math.max(bones,o.skeleton.bones.length);}
    if(o.isMesh&&o.morphTargetDictionary){morphNames=Object.keys(o.morphTargetDictionary);
      for(const a of (o.geometry.morphAttributes.position||[])) for(let i=0;i<a.array.length;i++) morphMax=Math.max(morphMax,Math.abs(a.array[i]));}});
  renderer.render(scene,cam); const base=grab(); const out={nonBlank:nonBlank(base),skinned,bones,morphNames,morphMax,clips:[]};
  if(opts.png) out.png=renderer.domElement.toDataURL('image/png');
  const mixer=new THREE.AnimationMixer(gltf.scene);
  for(const clip of gltf.animations){
    mixer.stopAllAction(); const act=mixer.clipAction(clip); act.reset().play();
    mixer.setTime(0); renderer.render(scene,cam); const f0=grab(); let best=0,nb=nonBlank(f0);
    for(const t of [0.2,0.4,0.6,0.8]){ mixer.setTime(t*clip.duration); renderer.render(scene,cam); const f=grab(); best=Math.max(best,diff(f0,f)); nb=Math.min(nb,nonBlank(f)); }
    out.clips.push({name:clip.name,duration:clip.duration,tracks:clip.tracks.length,maxPixelDiff:best,minNonBlank:nb});
    mixer.uncacheAction(clip);
  }
  if(opts.staticControl){ renderer.render(scene,cam); const a=grab(); renderer.render(scene,cam); out.staticDiff=diff(a,grab()); }
  renderer.renderLists.dispose(); return out;
};
window.ready=true;
</script>`;
await page.goto('http://qa.local/');
await page.waitForFunction('window.ready === true', null, { timeout: 30000 });
const glInfo = await page.evaluate(() => { const g = document.querySelector('canvas').getContext('webgl2'); const e = g.getExtension('WEBGL_debug_renderer_info'); return e ? g.getParameter(e.UNMASKED_RENDERER_WEBGL) : g.getParameter(g.RENDERER); });
console.log('WebGL renderer:', glInfo, '| browser:', browser.version());

const EXPECTED_CLIPS = ['ability_cast','attack_1','attack_2','attack_3','breathing','defeat','dodge','fall','heavy_strike','hit_reaction','idle','jump','landing','parry','roar','run','sprint','victory','walk','fall_glide','dash_slam','hit_stagger'];
const MIN_PIXELS = 200; // of 128x128 = 16384
const runtime = {};
for (const { f } of sums) {
  const isWorld = f.startsWith('worlds/');
  const r = await page.evaluate(([u, o]) => window.runGlb(u, o), [`/models/${f}`, { png: true, staticControl: isWorld }]);
  if (r.png) { fs.writeFileSync(path.join(outDir, f.replace(/\//g, '__') + '.png'), Buffer.from(r.png.split(',')[1], 'base64')); delete r.png; }
  runtime[f] = r;
  r.nonBlank >= MIN_PIXELS ? pass('positive', `render non-blank ${f} (${r.nonBlank}px)`) : fail(`blank render ${f} (${r.nonBlank}px)`);
  if (isWorld) {
    r.staticDiff === 0 ? pass('negative', `static control ${f}: identical re-render diff=0`) : fail(`static control nonzero diff ${f}`);
    continue;
  }
  if (r.skinned < 1 || r.bones < 25) fail(`${f}: skinned=${r.skinned} bones=${r.bones}`); else pass('positive', `${f} skinned mesh, ${r.bones} bones`);
  const names = r.clips.map((c) => c.name);
  const missing = EXPECTED_CLIPS.filter((c) => !names.includes(c));
  missing.length ? fail(`${f} missing clips ${missing}`) : pass('positive', `${f} all 22 clips present`);
  const still = r.clips.filter((c) => c.maxPixelDiff === 0).map((c) => c.name);
  const blankDuring = r.clips.filter((c) => c.minNonBlank < MIN_PIXELS).map((c) => c.name);
  still.length ? fail(`${f} clips with no visible motion: ${still}`) : pass('positive', `${f} every clip changes rendered pixels`);
  blankDuring.length ? fail(`${f} clips render blank mid-animation: ${blankDuring}`) : null;
  (r.morphNames.length === 5 && r.morphMax > 0) ? pass('positive', `${f} 5 morph targets with nonzero deltas`) : fail(`${f} morphs ${r.morphNames} max ${r.morphMax}`);
}

// ---------- 4. Negative runtime cases ----------
const empty = await page.evaluate(() => window.emptyScene());
empty === 0 ? pass('negative', 'empty scene detected as blank (0px)') : fail(`empty scene not blank: ${empty}`);
const src = fs.readFileSync(path.join(modelsDir, 'characters/bobs_bunny.glb'));
fs.writeFileSync(path.join(outDir, 'truncated.glb'), src.subarray(0, 4096));
const badMagic = Buffer.from(src); badMagic.write('XXXX', 0); fs.writeFileSync(path.join(outDir, 'badmagic.glb'), badMagic);
for (const n of ['truncated.glb', 'badmagic.glb', 'missing.glb']) {
  const r = await page.evaluate((u) => window.runGlb(u).then(() => 'loaded', (e) => 'rejected: ' + String(e && e.message || e).slice(0, 80)), `/neg/${n}`);
  r.startsWith('rejected') ? pass('negative', `loader rejects ${n} (${r})`) : fail(`loader accepted ${n}`);
}
await browser.close();

const report = { renderer: `three.js 0.160.0 WebGLRenderer / ${glInfo} / Chromium ${browser.version()} headless`, validation, runtime, ...results };
fs.writeFileSync(path.join(outDir, 'glb_runtime_report.json'), JSON.stringify(report, null, 1));
console.log(`\nSUMMARY positive=${results.positive.length} negative=${results.negative.length} failures=${results.failures.length}`);
process.exit(results.failures.length ? 1 : 0);
