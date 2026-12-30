// Luo Ekspertti-tason tehtävät: node generate-expert.js <koko> <määrä> <sekunnit> > tulos.json
// Tulos on [ratkaisu, jossa valmiit numerot ovat isoja kirjaimia (a = 1)].
const [N, want, secs] = process.argv.slice(2).map(Number);
const [BR, BC] = { 4: [2, 2], 6: [2, 3], 9: [3, 3], 16: [4, 4] }[N];
const S = require('./solver.js')(N, BR, BC), { shuffle, SIZE, P } = S;
// Säännöllinen ruudukko, jota sekoitetaan vaihtamalla kahden numeron ketjuja.
function full() {
  if (N < 16) return S.count(Array(SIZE).fill(0), 1, true)[0];
  const b = [0, 1, 2, 3], lines = () => shuffle(b.slice()).flatMap(x => shuffle(b.slice()).map(y => x * 4 + y));
  const r = lines(), k = lines(), d = shuffle([...Array(16).keys()]);
  const g = [...Array(256)].map((_, i) => { const y = r[i >> 4], x = k[i % 16]; return d[(y % 4 * 4 + (y >> 2) + x) % 16] + 1; });
  for (let t = 0; t < 3000; t++) {
    const a = 1 + (Math.random() * 16 | 0), e = 1 + (Math.random() * 16 | 0); if (a === e) continue;
    const at = shuffle([...Array(256).keys()].filter(c => g[c] === a))[0], seen = new Set(), st = [at];
    while (st.length) { const c = st.pop(); if (seen.has(c)) continue; seen.add(c); const o = g[c] === a ? e : a; for (const q of P[c]) if (g[q] === o && !seen.has(q)) st.push(q); }
    if (seen.size < 32) for (const c of seen) g[c] = g[c] === a ? e : a;
  }
  return g;
}
const hard = (g, r) => N === 4 ? S.singlesAtStart(g) <= 4
  : N === 6 ? r.top >= 4
  : r.steps[4] + r.steps[5] >= 2 && r.steps[5] <= 3; // vähintään kaksi vaativaa päättelyä, enintään kolme ketjua
const out = [], end = Date.now() + secs * 1000; let tries = 0, log = [];
while (out.length < want && Date.now() < end) {
  tries++; const sol = full(), g = sol.slice();
  for (const c of shuffle([...Array(SIZE).keys()])) { const v = g[c]; g[c] = 0; if (N === 16 ? !S.rate(g, 4) : S.count(g).length > 1) g[c] = v; }
  const r = S.rate(g); if (!r || !hard(g, r) || r.g.join() !== sol.join()) continue;
  const p = sol.map((v, i) => String.fromCharCode((g[i] ? 64 : 96) + v)).join(''); if (out.includes(p)) continue;
  out.push(p); log.push([g.filter(x => x).length, r.steps[4], r.steps[5]]);
}
const avg = i => (log.reduce((s, x) => s + x[i], 0) / log.length).toFixed(1);
console.error(`${N}x${N}: ${out.length} tehtävää, ${tries} yritystä, numeroita ${avg(0)}, tason 4 askelia ${avg(1)}, ketjuja ${avg(2)}`);
console.log(JSON.stringify(out));
