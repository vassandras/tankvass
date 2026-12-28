import * as T from 'three';

const SAND = 0xcba27c, SAND_DARK = 0xa37f5c, STEEL = 0x35322f, RUST = 0x7a3f2c;

function canvasTexture(w, h, draw) {
  const c = document.createElement('canvas');
  c.width = w; c.height = h;
  draw(c.getContext('2d'), w, h);
  const t = new T.CanvasTexture(c);
  t.colorSpace = T.SRGBColorSpace;
  t.anisotropy = 4;
  return t;
}
// Ismételhető véletlen, hogy a kopás mindig ugyanott legyen
let seed = 7;
const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;

function materials() {
  const worn = canvasTexture(256, 256, (g, w, h) => {
    g.fillStyle = '#ffffff'; g.fillRect(0, 0, w, h);
    for (let i = 0; i < 900; i++) { g.fillStyle = `rgba(${rnd() < 0.5 ? '90,55,25' : '255,235,200'},${rnd() * 0.07})`; const r = 1 + rnd() * 7; g.beginPath(); g.arc(rnd() * w, rnd() * h, r, 0, 7); g.fill(); }
    for (let i = 0; i < 60; i++) { g.fillStyle = `rgba(50,35,25,${0.2 + rnd() * 0.4})`; g.fillRect(rnd() * w, rnd() * h, 1 + rnd() * 3, 1 + rnd() * 2); }
  });
  worn.wrapS = worn.wrapT = T.RepeatWrapping;
  const m = (color, o = {}) => new T.MeshStandardMaterial({ color, roughness: 0.85, metalness: 0.05, ...o });
  return {
    sand: m(SAND, { map: worn }), dark: m(SAND_DARK, { map: worn }), steel: m(STEEL, { roughness: 0.6, metalness: 0.5 }),
    rust: m(RUST), rubber: m(0x1c1b1a), red: m(0xa8242a), black: m(0x0c0c0c), grey: m(0x8d9499, { metalness: 0.6, roughness: 0.4 })
  };
}

function mesh(geo, mat, x = 0, y = 0, z = 0) {
  const o = new T.Mesh(geo, mat);
  o.position.set(x, y, z);
  o.castShadow = o.receiveShadow = true;
  return o;
}
const box = (w, h, d, mat, x, y, z) => mesh(new T.BoxGeometry(w, h, d), mat, x, y, z);
const cyl = (r, h, mat, x, y, z, r2 = r, n = 24) => mesh(new T.CylinderGeometry(r2, r, h, n), mat, x, y, z);
const along = (o, axis) => { if (axis === 'x') o.rotation.z = Math.PI / 2; else o.rotation.x = Math.PI / 2; return o; };

/** Vízszintes metszetekből ([y, félszélesség, hátul, elöl]) felépített, síklapú test. */
function loft(levels, mat) {
  const p = [], uv = [];
  const ring = ([y, w, b, f]) => [[-w, y, b], [w, y, b], [w, y, f], [-w, y, f]];
  const quad = (a, b, c, d) => { for (const v of [a, b, c, a, c, d]) { p.push(...v); uv.push((v[0] + v[2]) * 0.3, (v[1] + v[2] * 0.3) * 0.3); } };
  for (let i = 0; i + 1 < levels.length; i++) {
    const a = ring(levels[i]), b = ring(levels[i + 1]);
    for (let k = 0; k < 4; k++) { const n = (k + 1) % 4; quad(a[n], a[k], b[k], b[n]); }
  }
  const lo = ring(levels[0]), hi = ring(levels[levels.length - 1]);
  quad(lo[0], lo[1], lo[2], lo[3]);
  quad(hi[3], hi[2], hi[1], hi[0]);
  const g = new T.BufferGeometry();
  g.setAttribute('position', new T.Float32BufferAttribute(p, 3));
  g.setAttribute('uv', new T.Float32BufferAttribute(uv, 2));
  g.computeVertexNormals();
  return mesh(g, mat);
}
/** Oldalnézeti profil ([z, y] pontok) kihúzva x irányban. */
function profile(points, width, mat, x = 0) {
  const s = new T.Shape(points.map(([z, y]) => new T.Vector2(z, y)));
  const g = new T.ExtrudeGeometry(s, { depth: width, bevelEnabled: false });
  g.rotateY(-Math.PI / 2);
  g.translate(x + width / 2, 0, 0);
  const uv = g.attributes.uv;
  for (let i = 0; i < uv.count; i++) uv.setXY(i, uv.getX(i) * 0.3, uv.getY(i) * 0.3);
  return mesh(g, mat);
}
function tube(points, r, mat) {
  return mesh(new T.TubeGeometry(new T.CatmullRomCurve3(points.map((p) => new T.Vector3(...p))), 24, r, 8), mat);
}

function buildTurret(m) {
  const g = new T.Group(), H = 1.4;
  g.add(cyl(1.3, 0.16, m.dark, 0, -0.06, 0, 1.3, 40));
  const front = [[0, 1.95], [0.25, 2.18], [0.55, 2.27], [0.85, 2.2], [1.12, 2.02], [H, 1.68]];
  const halfWidth = (y) => 1.62 - 0.62 * y / H;
  g.add(loft(front.map(([y, f]) => [y, halfWidth(y), -2.35 + 0.5 * y / H, f]), m.sand));
  // Löveg és párhuzamos ágyú egy emelhető csoportban
  const gun = new T.Group();
  gun.position.set(0, 0.62, 2.1);
  gun.add(along(cyl(0.3, 0.5, m.sand, 0, 0, 0.2, 0.25), 'z'), along(cyl(0.19, 2.1, m.sand, 0, 0, 1.35, 0.17), 'z'), along(cyl(0.14, 2.0, m.sand, 0, 0, 3.2, 0.12), 'z'),
    along(cyl(0.21, 0.62, m.sand, 0, 0, 4.4, 0.2), 'z'), along(cyl(0.115, 0.02, m.black, 0, 0, 4.72), 'z'),
    along(cyl(0.12, 0.3, m.sand, -0.52, 0, 0.12), 'z'), along(cyl(0.075, 1.7, m.sand, -0.52, 0, 0.95, 0.055), 'z'));
  const flash = mesh(new T.SphereGeometry(0.55, 12, 10), new T.MeshBasicMaterial({ color: 0xffd37a, transparent: true, opacity: 0.9 }), 0, 0, 5.2);
  flash.scale.set(0.8, 0.8, 1.7); flash.visible = false; flash.castShadow = false;
  const flashMg = mesh(new T.SphereGeometry(0.16, 8, 8), flash.material, -0.52, 0, 1.95);
  flashMg.visible = false; flashMg.castShadow = false;
  gun.add(flash, flashMg);
  g.add(gun);
  for (let i = 0; i < 7; i++) { const a = Math.PI * (0.05 + i * 0.15); g.add(mesh(new T.SphereGeometry(0.055, 8, 8), m.sand, -0.2 + Math.cos(a) * 0.72, 0.62 + Math.sin(a) * 0.45, 2.22)); }
  // Tető: parancsnoki kupola, búvónyílás, szellőző, periszkóp, antennák
  g.add(cyl(0.42, 0.14, m.sand, 0.42, H + 0.05, 0.3, 0.36), cyl(0.27, 0.1, m.dark, 0.42, H + 0.14, 0.3), cyl(0.3, 0.06, m.sand, -0.5, H + 0.02, 0.35));
  const dome = mesh(new T.SphereGeometry(0.28, 20, 8, 0, 7, 0, 1.2), m.sand, -0.5, H - 0.04, 0.35);
  g.add(dome, box(0.42, 0.04, 0.5, m.dark, 0.27, H + 0.02, -0.75), box(0.42, 0.04, 0.5, m.dark, -0.27, H + 0.02, -0.75), cyl(0.12, 0.45, m.sand, -0.55, H + 0.1, -1.72, 0.09), cyl(0.06, 0.35, m.sand, -0.55, H + 0.45, -1.72));
  for (const x of [0.62, 0.74]) g.add(tube([[x, H, -1.1], [x + 0.03, H + 0.7, -1.2], [x + 0.14, H + 1.3, -1.4]], 0.012, m.steel));
  // Légvédelmi géppuska a kupolán
  const mg = new T.Group();
  mg.add(along(cyl(0.035, 1.0, m.steel, 0, 0, 0.55), 'z'), box(0.11, 0.14, 0.5, m.steel, 0, 0, 0), box(0.14, 0.12, 0.18, m.steel, -0.12, 0, 0.05), cyl(0.03, 0.3, m.steel, 0, -0.2, 0.05));
  mg.position.set(0.42, H + 0.46, 0.68); mg.rotation.x = -0.25;
  g.add(mg);
  // Oldalak: ködgránátvetők, lánctalp-pótszemek, jelzések
  const numberTex = canvasTexture(256, 128, (c) => { c.font = '700 104px "Red Hat Display", Arial, sans-serif'; c.textAlign = 'center'; c.textBaseline = 'middle'; c.lineWidth = 12; c.strokeStyle = '#f2ead9'; c.strokeText('145', 128, 66); c.fillStyle = '#151515'; c.fillText('145', 128, 66); });
  const crossTex = canvasTexture(128, 128, (c) => {
    c.beginPath(); c.arc(64, 64, 62, 0, 7); c.clip(); c.fillStyle = '#b8272d'; c.fillRect(0, 0, 128, 128);
    c.fillStyle = '#f4f1ea'; c.fillRect(40, 0, 48, 128); c.fillRect(0, 40, 128, 48); c.fillStyle = '#2d7a4b'; c.fillRect(55, 14, 18, 100); c.fillRect(14, 55, 100, 18);
  });
  const lean = Math.atan2(0.62, H);
  for (const s of [-1, 1]) {
    const side = new T.Group();
    side.position.set(s * (halfWidth(0.7) + 0.012), 0.7, 0);
    side.rotation.set(0, s * Math.PI / 2, 0);
    const wall = new T.Group(); wall.rotation.x = -lean; side.add(wall);
    const decal = (tex, w, h, z, y) => { const d = new T.Mesh(new T.PlaneGeometry(w, h), new T.MeshStandardMaterial({ map: tex, transparent: true, roughness: 0.9, polygonOffset: true, polygonOffsetFactor: -2 })); d.position.set(-s * z, y, 0.005); wall.add(d); };
    decal(numberTex, 0.8, 0.4, 1.45, -0.12); decal(crossTex, 0.42, 0.42, -0.35, 0.2);
    for (const [z0, y] of [[0.65, 0.34], [-0.15, -0.16]]) for (let i = 0; i < 3; i++) {
      const t = cyl(0.055, 0.34, m.sand, -s * (z0 + i * 0.27), y + 0.06, 0.14, 0.065, 12); t.rotation.set(0.5, 0, s * 0.9); wall.add(t, box(0.14, 0.1, 0.1, m.dark, -s * (z0 + i * 0.27), y - 0.04, 0.04));
    }
    for (let i = 0; i < 2; i++) wall.add(box(0.72, 0.24, 0.09, m.rust, s * 1.35, 0.14 - i * 0.29, 0.05));
    for (const x of [-0.4, 0.4]) wall.add(box(0.07, 0.62, 0.12, m.steel, s * 1.35 + x, 0, 0.05));
    g.add(side);
  }
  return { group: g, gun, flash, flashMg };
}

function buildUpperHull(m) {
  const g = new T.Group(), Y = 1.9;
  g.add(profile([[-4.3, 1.42], [-4.3, Y], [2.75, Y], [4.42, 1.02], [4.3, 0.86], [2.7, 1.42]], 3.3, m.sand));
  for (const s of [-1, 1]) {
    // Lekerekített sárvédő a lánctalp felett
    const sh = new T.Shape(); sh.moveTo(0, 0); sh.lineTo(0.62, 0); sh.lineTo(0.62, 0.2); sh.quadraticCurveTo(0.6, 0.48, 0.3, 0.48); sh.lineTo(0, 0.48);
    const e = new T.ExtrudeGeometry(sh, { depth: 7.05, bevelEnabled: false, curveSegments: 8 });
    const uv = e.attributes.uv; for (let i = 0; i < uv.count; i++) uv.setXY(i, uv.getX(i) * 0.3, uv.getY(i) * 0.3);
    if (s < 0) { e.scale(-1, 1, 1); const ix = e.attributes.position.array; for (let i = 0; i < ix.length; i += 9) for (let k = 0; k < 3; k++) { const t = ix[i + k]; ix[i + k] = ix[i + 3 + k]; ix[i + 3 + k] = t; } e.computeVertexNormals(); }
    g.add(mesh(e, m.sand, s * 1.6, 1.42, -4.3));
    const slope = profile([[2.75, 1.42], [2.75, Y - 0.02], [4.42, 1.0], [4.3, 0.86]], 0.6, m.sand, s * 1.93); g.add(slope);
    for (let i = 0; i < 8; i++) { const p = box(0.06, 0.48, 0.85, m.sand, s * 2.25, 1.24, -3.86 + i * 0.88); p.rotation.z = s * 0.1; g.add(p); }
    g.add(tube([[s * 2.3, 1.62, -1.6], [s * 2.34, 1.5, -0.4], [s * 2.34, 1.56, 0.7], [s * 2.3, 1.46, 2.2]], 0.032, m.steel));
    const bar = along(cyl(0.022, 0.9, m.rust, s * 2.3, 1.58, -3.2), 'z'); g.add(bar, box(0.1, 0.16, 0.14, m.steel, s * 2.3, 1.58, -3.6));
    // Kipufogó
    g.add(cyl(0.2, 0.42, m.sand, s * 0.62, 1.3, -4.45, 0.26), tube([[s * 0.62, 1.5, -4.45], [s * 0.62, 1.75, -4.47], [s * 0.6, 1.95, -4.62], [s * 0.56, 2.02, -4.86]], 0.085, m.rust));
    // Szellőzőrács a motortéren
    const grille = canvasTexture(128, 160, (c) => { c.fillStyle = '#a57d4c'; c.fillRect(0, 0, 128, 160); c.fillStyle = '#17120d'; for (let y = 10; y < 150; y += 14) for (let x = 8; x < 120; x += 9) c.fillRect(x, y, 5, 10); });
    g.add(mesh(new T.BoxGeometry(1.05, 0.05, 1.5), new T.MeshStandardMaterial({ map: grille, roughness: 0.9 }), s * 0.86, Y + 0.02, -3.2));
    g.add(box(0.26, 0.05, 1.3, m.steel, s * 1.72, Y + 0.01, -3.2));
    for (const z of [-4.0, -2.35]) g.add(cyl(0.05, 0.12, m.sand, s * 1.45, Y + 0.05, z));
  }
  g.add(cyl(0.3, 0.08, m.dark, 0, Y + 0.04, -3.2), cyl(0.17, 0.12, m.sand, 0, Y + 0.06, -3.2), cyl(0.17, 0.07, m.dark, 0, Y + 0.03, -3.75), cyl(0.17, 0.07, m.dark, 0, Y + 0.03, -2.65));
  const ext = along(cyl(0.075, 0.42, m.red, 0.95, Y + 0.12, -3.6), 'x'); g.add(ext);
  g.add(cyl(1.42, 0.06, m.dark, 0, Y + 0.02, 0, 1.42, 40));
  for (const x of [-0.85, 0.85]) { g.add(cyl(0.38, 0.09, m.sand, x, Y + 0.04, 2.25, 0.34), mesh(new T.SphereGeometry(0.24, 16, 8, 0, 7, 0, 1.3), m.sand, x, Y + 0.02, 2.25)); }
  // Homloklemez: golyós géppuska, fényszóró
  const nose = new T.Group(); nose.position.set(0, 1.5, 3.6); nose.rotation.x = 0.485;
  nose.add(mesh(new T.SphereGeometry(0.27, 18, 10, 0, 7, 0, 1.5), m.sand, -0.75, -0.02, 0), along(cyl(0.03, 0.3, m.steel, -0.75, 0.2, 0.3), 'z'), cyl(0.09, 0.2, m.sand, 0.25, 0.1, -0.1), mesh(new T.SphereGeometry(0.12, 14, 10), m.sand, 0.25, 0.26, -0.1));
  g.add(nose);
  return g;
}

const TRACK = (() => { // A lánctalp útja oldalnézetben, [z, y]
  const pts = [], arc = (cz, cy, r, a0, a1, n) => { for (let i = 0; i <= n; i++) { const a = a0 + (a1 - a0) * i / n; pts.push(new T.Vector3(0, cy + Math.sin(a) * r, cz + Math.cos(a) * r)); } };
  arc(3.72, 0.78, 0.5, -1.0, Math.PI / 2, 10); arc(-3.72, 0.74, 0.5, Math.PI / 2, Math.PI + 1.0, 10);
  for (let i = 0; i <= 12; i++) pts.push(new T.Vector3(0, 0.05, -3.05 + i * 0.5));
  const c = new T.CatmullRomCurve3(pts, true, 'catmullrom', 0.4), N = 600, p = c.getSpacedPoints(N);
  return { length: c.getLength(), at(u) { const f = ((u % 1) + 1) % 1 * N, i = Math.floor(f), k = f - i, a = p[i], b = p[i + 1]; return [a.z + (b.z - a.z) * k, a.y + (b.y - a.y) * k, Math.atan2(b.y - a.y, b.z - a.z)]; } };
})();

function buildLowerHull(m) {
  const g = new T.Group(), sides = [];
  g.add(box(2.3, 0.1, 7.6, m.dark, 0, 0.5, -0.1), box(2.3, 0.85, 0.1, m.dark, 0, 0.92, -3.95), profile([[3.65, 0.45], [3.65, 1.3], [4.05, 1.0], [3.95, 0.6]], 2.3, m.dark));
  for (const s of [-1, 1]) {
    g.add(box(0.1, 0.85, 7.6, m.dark, s * 1.12, 0.92, -0.1));
    const wheels = [], X = s * 1.72;
    for (let i = 0; i < 8; i++) {
      const w = new T.Group(), out = i % 2 ? 0.2 : -0.16;
      w.position.set(X + s * out, 0.56, -2.95 + i * 0.84);
      w.add(along(cyl(0.47, 0.24, m.rubber, 0, 0, 0, 0.47, 32), 'x'), along(cyl(0.4, 0.27, m.sand, 0, 0, 0, 0.4, 32), 'x'), along(cyl(0.29, 0.29, m.dark, 0, 0, 0, 0.29, 28), 'x'), along(cyl(0.12, 0.42, m.sand, 0, 0, 0, 0.12), 'x'));
      for (let k = 0; k < 6; k++) { const a = k * Math.PI / 3; w.add(along(cyl(0.035, 0.31, m.steel, 0, Math.cos(a) * 0.2, Math.sin(a) * 0.2, 0.035, 8), 'x')); }
      g.add(w); wheels.push([w, 0.47]);
    }
    for (const [z, y] of [[3.72, 0.78], [-3.72, 0.74]]) {
      const w = new T.Group(); w.position.set(X, y, z);
      w.add(along(cyl(0.16, 0.8, m.sand, 0, 0, 0), 'x'));
      for (const x of [-0.3, 0.3]) {
        const rim = mesh(new T.TorusGeometry(0.38, 0.05, 8, 28), m.sand, x, 0, 0); rim.rotation.y = Math.PI / 2; w.add(rim);
        for (let k = 0; k < 10; k++) { const sp = box(0.05, 0.36, 0.06, m.sand, x, 0, 0); const h = new T.Group(); sp.position.y = 0.2; h.add(sp); h.rotation.x = k * Math.PI / 5; w.add(h); }
      }
      g.add(w); wheels.push([w, 0.5]);
    }
    const N = 104, links = new T.InstancedMesh(new T.BoxGeometry(0.98, 0.07, TRACK.length / N * 0.8), m.steel, N), pads = new T.InstancedMesh(new T.BoxGeometry(0.7, 0.05, 0.07), m.rust, N);
    links.castShadow = links.receiveShadow = true;
    links.frustumCulled = pads.frustumCulled = false;
    g.add(links, pads);
    const o = new T.Object3D();
    const place = (dist) => {
      for (let i = 0; i < N; i++) {
        const [z, y, a] = TRACK.at(i / N - dist / TRACK.length);
        o.position.set(X, y, z); o.rotation.set(-a, 0, 0); o.updateMatrix(); links.setMatrixAt(i, o.matrix);
        o.position.set(X, y + Math.cos(a) * 0.05, z - Math.sin(a) * 0.05); o.updateMatrix(); pads.setMatrixAt(i, o.matrix);
      }
      links.instanceMatrix.needsUpdate = pads.instanceMatrix.needsUpdate = true;
      for (const [w, r] of wheels) w.rotation.x = dist / r;
    };
    place(0);
    sides.push(place);
  }
  return { group: g, sides }; // sides[0]: x < 0
}

function label(text, bg, fg = '#ffffff') {
  return canvasTexture(256, 128, (c) => { c.fillStyle = bg; c.fillRect(0, 0, 256, 128); c.fillStyle = fg; c.font = '700 56px "Red Hat Display", Arial, sans-serif'; c.textAlign = 'center'; c.textBaseline = 'middle'; c.fillText(text, 128, 66); });
}
function buildElectronics(m) {
  const g = new T.Group(), parts = {};
  const part = (id, x, y, z, ...children) => { const p = new T.Group(); p.position.set(x, y, z); p.add(...children); g.add(p); parts[id] = p; };
  const lab = (w, h, d, text, bg) => mesh(new T.BoxGeometry(w, h, d), new T.MeshStandardMaterial({ map: label(text, bg), roughness: 0.6 }));
  const std = (c) => new T.MeshStandardMaterial({ color: c, roughness: 0.55 });
  g.add(box(2.1, 0.05, 7.0, std(0x23272b), 0, 0.62, -0.1));
  part('drive', 0.52, 0.9, 1.7, lab(0.85, 0.5, 1.7, '2S', '#1d5fa8'));
  part('logic', -0.55, 0.86, 1.7, lab(0.75, 0.42, 1.4, '3S', '#c4681a'));
  const esp = std(0x14663f);
  part('esp', 0, 0.72, 0.1, mesh(new T.BoxGeometry(0.95, 0.06, 1.0), esp), box(0.42, 0.09, 0.5, m.grey, 0, 0.07, 0.15), box(0.24, 0.1, 0.16, m.grey, 0, 0.06, -0.42), box(0.06, 0.08, 0.8, std(0x111111), 0.4, 0.06, 0), box(0.06, 0.08, 0.8, std(0x111111), -0.4, 0.06, 0));
  part('sound', 0, 0.85, 3.05, cyl(0.42, 0.24, std(0x16181a), 0, 0.05, 0, 0.5, 32), cyl(0.36, 0.26, std(0x5e8d9c), 0, 0.06, 0, 0.36, 32), cyl(0.14, 0.3, std(0x16181a), 0, 0.06, 0));
  for (const [id, s] of [['left', 1], ['right', -1]]) { // Bal oldal: +x, mert a tank +z felé néz
    part(id, s * 0.55, 0.95, -2.55,
      along(cyl(0.34, 0.95, std(0x9aa3a8), 0, 0, 0, 0.34, 32), 'z'), along(cyl(0.35, 0.3, std(0x03494e), 0, 0, 0.1, 0.35, 32), 'z'), along(cyl(0.05, 0.4, m.grey, 0, 0, -0.62), 'z'), box(0.7, 0.62, 0.28, m.grey, 0, 0, -0.72),
      box(0.72, 0.28, 0.72, std(0x17191b), 0, -0.13, 1.1), cyl(0.24, 0.08, std(0x3f555e), 0, 0.05, 1.1), tube([[s * 0.1, 0, 0.75], [s * 0.18, 0.18, 0.6], [s * 0.1, 0.1, 0.45]], 0.03, m.red));
  }
  g.add(tube([[0.45, 0.95, 0.8], [0.55, 1.1, 0.0], [0.55, 0.95, -1.0]], 0.035, m.red), tube([[0.6, 0.95, 0.8], [0.72, 1.05, 0.0], [0.7, 0.92, -1.0]], 0.035, m.black), tube([[0.4, 0.95, 0.8], [-0.2, 1.15, -0.5], [-0.5, 0.95, -1.0]], 0.035, m.red));
  return { group: g, parts };
}

function buildTank() {
  seed = 7;
  const m = materials(), root = new T.Group();
  const turret = buildTurret(m), upper = buildUpperHull(m), lower = buildLowerHull(m), elec = buildElectronics(m);
  turret.group.position.y = 2.0;
  root.add(turret.group, upper, lower.group, elec.group);
  return { root, turret, upper, lower, elec };
}

function setup(canvas, draw) {
  const renderer = new T.WebGLRenderer({ canvas, antialias: true, alpha: true, preserveDrawingBuffer: true });
  renderer.shadowMap.enabled = true;
  renderer.shadowMap.type = T.PCFSoftShadowMap;
  renderer.toneMapping = T.ACESFilmicToneMapping;
  renderer.toneMappingExposure = 1.15;
  const scene = new T.Scene(), camera = new T.PerspectiveCamera(30, 1, 0.1, 200);
  scene.add(new T.HemisphereLight(0xdfeaf0, 0x3a2c1c, 1.5));
  const sun = new T.DirectionalLight(0xfff4e6, 2.6);
  sun.position.set(7, 12, 6); sun.castShadow = true; sun.shadow.mapSize.set(2048, 2048); sun.shadow.bias = -0.0004; sun.shadow.normalBias = 0.03;
  Object.assign(sun.shadow.camera, { left: -9, right: 9, top: 9, bottom: -9, far: 40 });
  const rim = new T.DirectionalLight(0x7cb3c4, 1.4); rim.position.set(-8, 5, -9);
  scene.add(sun, sun.target, rim);
  const fit = () => {
    const w = canvas.clientWidth, h = canvas.clientHeight;
    if (!w || !h) return;
    renderer.setPixelRatio(Math.min(devicePixelRatio || 1, 2));
    renderer.setSize(w, h, false);
    camera.aspect = w / h; camera.updateProjectionMatrix();
    draw();
  };
  const ro = new ResizeObserver(fit); ro.observe(canvas);
  return { renderer, scene, camera, sun, fit, dispose() { ro.disconnect(); scene.traverse((o) => { o.geometry?.dispose(); }); renderer.dispose(); } };
}
const still = () => matchMedia('(prefers-reduced-motion: reduce)').matches;

/** Robbantott ábra. onFrame(anchors): az alkatrészek képernyő-helye { id: [x, y] }. */
export function createExploded(canvas, { onFrame }) {
  let raf = 0, yaw = 0.72, target = 1, k = 1, selected = null;
  const v = setup(canvas, () => request());
  const tank = buildTank(); v.scene.add(tank.root);
  const anchors = { turret: [tank.turret.group, 0, 0.7, 0], ...Object.fromEntries(Object.entries(tank.elec.parts).map(([id, p]) => [id, [p, 0, 0.1, 0]])) };
  const p = new T.Vector3();
  function frame() {
    raf = 0;
    if (Math.abs(target - k) > 0.002 && !still()) { k += (target - k) * 0.14; request(); } else k = target;
    tank.turret.group.position.y = 2.0 + 5.7 * k; tank.upper.position.y = 3.7 * k; tank.elec.group.position.y = 1.35 * k; tank.lower.group.position.y = -1.3 * k;
    tank.root.rotation.y = yaw;
    v.camera.position.set(0, 9 + 5 * k, 25 + 5 * k); v.camera.lookAt(0, 1.0 + 1.35 * k, 0);
    v.renderer.render(v.scene, v.camera);
    const out = {};
    for (const id in anchors) { const [o, x, y, z] = anchors[id]; p.set(x, y, z); o.localToWorld(p); p.project(v.camera); out[id] = [(p.x + 1) / 2 * canvas.clientWidth, (1 - p.y) / 2 * canvas.clientHeight]; }
    onFrame?.(out);
  }
  const request = () => { raf ||= requestAnimationFrame(frame); };
  const glow = new Map();
  return {
    explode(on) { target = on ? 1 : 0; request(); },
    turn(d) { yaw += d; request(); },
    select(id) {
      if (id === selected) return;
      for (const [o, mat] of glow) o.material = mat;
      glow.clear(); selected = id;
      const group = id && anchors[id][0];
      group?.traverse((o) => { if (o.isMesh && o.material.emissive) { glow.set(o, o.material); o.material = o.material.clone(); o.material.emissive.set(0x5e8d9c); o.material.emissiveIntensity = 0.55; } });
      request();
    },
    dispose() { cancelAnimationFrame(raf); raf = -1; v.dispose(); }
  };
}

/** Vezérlőnézet: a kapott lánctalp- és toronyállapotot mutatja. A hajtás szabályai a vezérlőben (szimulátorban) élnek. */
export function createDrive(canvas, { onHeading }) {
  const now = { left: 0, right: 0, turret: 0, lift: 0 };
  let raf = 0, last = 0, heading = 0.55, turret = 0, lift = 0, distL = 0, distR = 0, fire = 0, mgOn = false, mgClock = 0, sent = null;
  const pos = new T.Vector3();
  const v = setup(canvas, () => request());
  v.scene.background = new T.Color(0x050607); v.scene.fog = new T.Fog(0x050607, 22, 52);
  const tank = buildTank(); v.scene.add(tank.root);
  const tex = canvasTexture(256, 256, (c) => { c.fillStyle = '#0f1315'; c.fillRect(0, 0, 256, 256); c.strokeStyle = '#1d262a'; c.lineWidth = 2; for (let i = 0; i <= 256; i += 64) { c.beginPath(); c.moveTo(i, 0); c.lineTo(i, 256); c.moveTo(0, i); c.lineTo(256, i); c.stroke(); } c.strokeStyle = '#34505a'; c.lineWidth = 4; c.strokeRect(0, 0, 256, 256); });
  tex.wrapS = tex.wrapT = T.RepeatWrapping; tex.repeat.set(20, 20); tex.anisotropy = 16;
  const ground = mesh(new T.PlaneGeometry(160, 160), new T.MeshStandardMaterial({ map: tex, roughness: 1 })); ground.rotation.x = -Math.PI / 2; ground.castShadow = false; v.scene.add(ground);
  const rings = new T.Group();
  for (const r of [6.5, 11]) { const ring = new T.Mesh(new T.RingGeometry(r - 0.025, r + 0.025, 96), new T.MeshBasicMaterial({ color: 0x5e8d9c, transparent: true, opacity: 0.45 })); ring.rotation.x = -Math.PI / 2; rings.add(ring); }
  rings.position.y = 0.02; v.scene.add(rings);
  const cam = new T.Vector3(), look = new T.Vector3();
  let placed = false;
  const near = (a, b) => Math.abs(a - b) < 0.05;
  function frame(t) {
    raf = 0;
    const dt = Math.min((t - (last || t)) / 1000, 0.05); last = t;
    const ease = 1 - Math.exp(-12 * dt);
    turret += (((now.turret - turret + 540) % 360) - 180) * ease; // A rövidebb irányba fordul
    lift += (now.lift - lift) * ease;
    const vl = now.left * 0.045, vr = now.right * 0.045, speed = (vl + vr) / 2;
    distL += vl * dt; distR += vr * dt;
    heading -= (vl - vr) / 3.4 * dt;
    pos.x += Math.sin(heading) * speed * dt; pos.z += Math.cos(heading) * speed * dt;
    tank.root.position.copy(pos); tank.root.rotation.y = heading;
    tank.lower.sides[1](distL); tank.lower.sides[0](distR);
    fire = Math.max(0, fire - dt); mgClock += dt;
    tank.turret.group.rotation.y = -turret * Math.PI / 180;
    tank.turret.gun.rotation.x = -lift * Math.PI / 180;
    tank.turret.gun.position.z = 2.1 - Math.min(1, fire / 0.35) * 0.45;
    tank.turret.flash.visible = fire > 0.38; tank.turret.flashMg.visible = mgOn && Math.floor(mgClock * 18) % 2 === 0;
    ground.position.set(pos.x, 0, pos.z); tex.offset.set(pos.x / 8, -pos.z / 8); rings.position.set(pos.x, 0.02, pos.z);
    v.sun.position.set(pos.x + 7, 12, pos.z + 6); v.sun.target.position.copy(pos);
    cam.set(pos.x - Math.sin(heading + 0.5) * 19, 10.4, pos.z - Math.cos(heading + 0.5) * 19);
    if (!placed || still()) v.camera.position.copy(cam); else v.camera.position.lerp(cam, 1 - Math.exp(-2.2 * dt));
    placed = true;
    v.camera.lookAt(look.set(pos.x, 0.5, pos.z));
    v.renderer.render(v.scene, v.camera);
    const deg = ((Math.round(-heading * 180 / Math.PI) % 360) + 360) % 360;
    if (deg !== sent) { sent = deg; onHeading?.(deg); }
    const turning = !near(((now.turret - turret + 540) % 360) - 180, 0) || !near(lift, now.lift);
    if (now.left || now.right || fire || mgOn || turning || v.camera.position.distanceTo(cam) > 0.05) request(); else last = 0;
  }
  const request = () => { raf ||= requestAnimationFrame(frame); };
  return {
    /** left, right: előjeles %, turret és lift: fok. */
    update(state) { Object.assign(now, state); request(); },
    fire() { fire = 0.45; request(); },
    machineGun(on) { mgOn = on; request(); },
    dispose() { cancelAnimationFrame(raf); raf = -1; v.dispose(); }
  };
}
