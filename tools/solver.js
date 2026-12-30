// Ratkaisija, joka mittaa sudokun vaikeuden päättelytekniikoiden mukaan.
// Tasot: 1 yksinäiset, 2 lukitut ja parit, 3 kolmikot ja X-wing,
// 4 nelikot, swordfish, XY-wing, XYZ-wing ja väritys, 5 pakottava ketju (oletus johtaa ristiriitaan).
module.exports = (N, BR, BC) => {
  const FULL = (1 << N) - 1, SIZE = N * N, idx = [...Array(N).keys()];
  const box = c => ((c / N | 0) / BR | 0) * BR + ((c % N) / BC | 0);
  const U = [...idx.map(i => idx.map(j => i * N + j)), ...idx.map(i => idx.map(j => j * N + i)), ...idx.map(i => [...Array(SIZE).keys()].filter(c => box(c) === i))];
  const P = [...Array(SIZE).keys()].map(c => [...new Set(U.filter(u => u.includes(c)).flat())].filter(x => x !== c));
  const sees = P.map(p => { const a = new Uint8Array(SIZE); for (const x of p) a[x] = 1; return a; });
  const bc = m => { let n = 0; while (m) { m &= m - 1; n++; } return n; };
  const shuffle = a => { for (let i = a.length; i > 1;) { const j = Math.random() * i-- | 0; [a[i], a[j]] = [a[j], a[i]]; } return a; };

  // Etsii k joukkoa, joiden yhdiste on k alkiota.
  function subset(ms, k, hit) {
    const list = []; for (let i = 0; i < ms.length; i++) { const n = bc(ms[i]); if (n > 1 && n <= k) list.push(i); }
    const rec = (s, o, p, chosen) => {
      if (p === k) return hit(o, chosen);
      for (let i = s; i < list.length; i++) { const q = o | ms[list[i]]; if (bc(q) <= k && rec(i + 1, q, p + 1, chosen | 1 << list[i])) return true; }
      return false;
    };
    return rec(0, 0, 0, 0);
  }
  function start(g) {
    const s = { g: g.slice(), m: new Int32Array(SIZE), left: 0, bad: false };
    for (let c = 0; c < SIZE; c++) if (!g[c]) { let x = FULL; for (const p of P[c]) if (g[p]) x &= ~(1 << g[p] - 1); s.m[c] = x; s.left++; if (!x) s.bad = true; }
    return s;
  }
  function set(s, c, b) { s.g[c] = 32 - Math.clz32(b); s.m[c] = 0; s.left--; for (const p of P[c]) if (s.m[p] & b) { s.m[p] &= ~b; if (!s.m[p]) s.bad = true; } }
  function singles(s) {
    for (let go = true; go && !s.bad;) {
      go = false;
      for (let c = 0; c < SIZE; c++) { const x = s.m[c]; if (x && !(x & x - 1)) { set(s, c, x); go = true; if (s.bad) return; } }
      for (const u of U) {
        let a = 0, b = 0, done = 0; for (const c of u) { b |= a & s.m[c]; a |= s.m[c]; if (s.g[c]) done |= 1 << s.g[c] - 1; }
        if ((a | done) !== FULL) { s.bad = true; return; }
        const o = a & ~b; if (o) for (const c of u) { const x = s.m[c] & o; if (x) { if (x & x - 1) { s.bad = true; return; } set(s, c, x); go = true; if (s.bad) return; } }
      }
    }
  }
  const rm = (s, c, x) => { if (s.m[c] & x) { s.m[c] &= ~x; if (!s.m[c]) s.bad = true; return true; } return false; };
  function locked(s) {
    let h = false;
    for (let b = 0; b < N; b++) for (const c0 of [0, N]) for (let l = 0; l < N; l++) {
      const B = U[2 * N + b], line = U[c0 + l]; let I = 0, ob = 0, ol = 0;
      for (const c of B) line.includes(c) ? I |= s.m[c] : ob |= s.m[c];
      if (!I) continue; for (const c of line) if (box(c) !== b) ol |= s.m[c];
      const x = I & ~ob & ol, y = I & ~ol & ob;
      if (x) for (const c of line) if (box(c) !== b) h = rm(s, c, x) || h;
      if (y) for (const c of B) if (!line.includes(c)) h = rm(s, c, y) || h;
    }
    return h;
  }
  function subs(s, k) {
    for (const u of U) {
      if (subset(u.map(c => s.m[c]), k, (o, ch) => { let z = false; u.forEach((c, i) => { if (!(ch >> i & 1)) z = rm(s, c, o) || z; }); return z; })) return true;
      if (subset(idx.map(d => u.reduce((a, c, i) => a | (s.m[c] >> d & 1) << i, 0)), k, (cells, ds) => { let z = false; u.forEach((c, i) => { if (cells >> i & 1) z = rm(s, c, FULL & ~ds) || z; }); return z; })) return true;
    }
    return false;
  }
  function fish(s, k) {
    for (let d = 0; d < N; d++) for (const t of [0, N]) {
      const at = idx.map(r => U[t + r].reduce((a, c, i) => a | (s.m[c] >> d & 1) << i, 0));
      if (subset(at, k, (cols, rows) => { let z = false; for (let r = 0; r < N; r++) if (!(rows >> r & 1)) for (let i = 0; i < N; i++) if (cols >> i & 1) z = rm(s, U[t + r][i], 1 << d) || z; return z; })) return true;
    }
    return false;
  }
  function wings(s) {
    for (let p = 0; p < SIZE; p++) {
      const n = bc(s.m[p]); if (n !== 2 && n !== 3) continue;
      const w = P[p].filter(c => bc(s.m[c]) === 2);
      for (let i = 0; i < w.length; i++) for (let j = i + 1; j < w.length; j++) {
        const a = s.m[w[i]], b = s.m[w[j]], z = a & b;
        if (bc(z) !== 1 || (a | b | s.m[p]) !== (a | b) || bc(a | b) !== 3) continue;
        if (n === 2 ? s.m[p] !== (a ^ b) : s.m[p] !== (a | b)) continue;
        let h = false; for (const c of P[w[i]]) if (sees[w[j]][c] && c !== p && (n === 2 || sees[p][c])) h = rm(s, c, z) || h;
        if (h) return true;
      }
    }
    return false;
  }
  function coloring(s) {
    for (let d = 0; d < N; d++) {
      const b = 1 << d, link = new Map();
      for (const u of U) { const x = u.filter(c => s.m[c] & b); if (x.length === 2) for (const [p, q] of [x, [x[1], x[0]]]) link.set(p, [...(link.get(p) || []), q]); }
      const seen = new Set();
      for (const c0 of link.keys()) {
        if (seen.has(c0)) continue; const col = [[c0], []], q = [[c0, 0]]; seen.add(c0);
        while (q.length) { const [c, k] = q.pop(); for (const e of link.get(c)) if (!seen.has(e)) { seen.add(e); col[1 - k].push(e); q.push([e, 1 - k]); } }
        for (const k of [0, 1]) if (col[k].some((x, i) => col[k].some((y, j) => j > i && sees[x][y]))) { for (const c of col[k]) rm(s, c, b); return true; }
        let h = false; for (let c = 0; c < SIZE; c++) if (s.m[c] & b && !seen.has(c) && col[0].some(x => sees[x][c]) && col[1].some(x => sees[x][c])) h = rm(s, c, b) || h;
        if (h) return true;
      }
    }
    return false;
  }
  function chain(s) {
    const cells = [...Array(SIZE).keys()].filter(c => s.m[c]).sort((a, b) => bc(s.m[a]) - bc(s.m[b]));
    for (const c of cells) for (let d = 0; d < N; d++) if (s.m[c] >> d & 1) {
      const t = { g: s.g.slice(), m: s.m.slice(), left: s.left, bad: false }; set(t, c, 1 << d); if (!t.bad) singles(t);
      if (t.bad) { rm(s, c, 1 << d); return true; }
    }
    return false;
  }
  // Palauttaa null, jos tehtävä ei ratkea tekniikoilla tasoon max asti.
  function rate(g, max = 5) {
    const s = start(g), r = { top: 1, steps: [0, 0, 0, 0, 0, 0] };
    for (;;) {
      singles(s); if (s.bad) return null; if (!s.left) { r.g = s.g; return r; }
      const level = max > 1 && (locked(s) || subs(s, 2)) ? 2 : max > 2 && (subs(s, 3) || fish(s, 2)) ? 3
        : max > 3 && (subs(s, 4) || fish(s, 3) || wings(s) || coloring(s)) ? 4 : max > 4 && chain(s) ? 5 : 0;
      if (!level || s.bad) return null;
      r.steps[level]++; r.top = Math.max(r.top, level);
    }
  }
  // Laskee ratkaisut (enintään max) peruutushaulla, tekniikoista riippumatta.
  function count(g, max = 2, random = false) {
    const found = [];
    (function go(s) {
      singles(s); if (s.bad) return; if (!s.left) { found.push(s.g); return; }
      let b = -1, n = 99; for (let c = 0; c < SIZE; c++) if (s.m[c]) { const k = bc(s.m[c]); if (k < n) { n = k; b = c; } }
      let ds = idx.filter(d => s.m[b] >> d & 1); if (random) shuffle(ds);
      for (const d of ds) { const t = { g: s.g.slice(), m: s.m.slice(), left: s.left, bad: false }; set(t, b, 1 << d); if (!t.bad) go(t); if (found.length >= max) return; }
    })(start(g));
    return found;
  }
  return { U, P, SIZE, rate, count, shuffle, singlesAtStart: g => { const s = start(g); let n = 0; for (let c = 0; c < SIZE; c++) { if (!s.m[c]) continue; if (bc(s.m[c]) === 1 || idx.some(d => s.m[c] >> d & 1 && U.some(u => u.includes(c) && u.filter(x => s.m[x] >> d & 1).length === 1))) n++; } return n; } };
};
