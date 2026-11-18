// Converts legacy Kotlin/Java content DSL into JSON for the new Learn section.
// Usage: node convert.js <legacyActivitiesDir> <outFile>
const fs = require("fs");
const path = require("path");

const [, , dir, outFile] = process.argv;

// ---------- tiny tokenizer/parser for the Kotlin DSL ----------
function tokenize(src) {
  const toks = [];
  let i = 0;
  while (i < src.length) {
    const c = src[i];
    if (/\s/.test(c)) { i++; continue; }
    if (src.startsWith("//", i)) { while (i < src.length && src[i] !== "\n") i++; continue; }
    if (c === '"') {
      let s = ""; i++;
      while (src[i] !== '"') {
        if (src[i] === "\\") { const n = src[i + 1]; s += n === "n" ? "\n" : n === "t" ? "\t" : n; i += 2; }
        else s += src[i++];
      }
      i++; toks.push({ t: "str", v: s }); continue;
    }
    if (/[A-Za-z_]/.test(c)) { let s = ""; while (/[A-Za-z0-9_.]/.test(src[i])) s += src[i++]; toks.push({ t: "id", v: s }); continue; }
    if (/[0-9]/.test(c)) { let s = ""; while (/[0-9.]/.test(src[i])) s += src[i++]; toks.push({ t: "num", v: s }); continue; }
    toks.push({ t: "p", v: c }); i++;
  }
  return toks;
}

function parser(toks) {
  let p = 0;
  const peek = () => toks[p];
  const next = () => toks[p++];
  const expect = (v) => { const t = next(); if (t.v !== v) throw new Error(`expected ${v} got ${t.v} at ${p}`); };
  function value() {
    let v = primary();
    while (peek() && peek().v === "+") { next(); v = v + primary(); }
    if (peek() && peek().t === "id" && peek().v === "to") { next(); return { pair: [v, value()] }; }
    return v;
  }
  function primary() {
    const t = next();
    if (t.t === "str") return t.v;
    if (t.t === "num") return Number(t.v);
    if (t.t === "id") {
      if (t.v === "null") return null;
      if (t.v === "true" || t.v === "false") return t.v === "true";
      if (peek() && peek().v === "(") return call(t.v);
      return { ref: t.v };
    }
    throw new Error("unexpected " + JSON.stringify(t));
  }
  function call(name) {
    expect("(");
    const args = []; const named = {};
    while (peek().v !== ")") {
      if (peek().t === "id" && toks[p + 1] && toks[p + 1].v === "=" && toks[p + 2] && toks[p + 2].v !== "=") {
        const k = next().v; next(); named[k] = value();
      } else args.push(value());
      if (peek().v === ",") next();
    }
    expect(")");
    if (name === "listOf") return args;
    if (name === "mapOf") return Object.fromEntries(args.map((a) => a.pair));
    return { call: name, args, named };
  }
  return { value, peek, next, get pos() { return p; }, set pos(v) { p = v; } };
}

// ---------- ServiceDetailActivity: `"Army" -> listOf(KnowledgeCategory(...))` ----------
function category(c) {
  const [title, description] = c.args;
  const n = c.named;
  const blocks = [];
  const subItems = n.subItems ?? c.args[2] ?? [];
  if (subItems.length) blocks.push({ type: "items", items: subItems.map((s) => ({ title: s.args[0], body: s.args[1], ...(s.args[2] || s.named.mapUrl ? { mapUrl: s.args[2] ?? s.named.mapUrl } : {}) })) });
  if (n.rankGroups) blocks.push({ type: "ranks", groups: Object.entries(n.rankGroups).map(([k, v]) => ({ name: k, ranks: v })) });
  if (n.selectableItems) blocks.push({ type: "items", items: Object.entries(n.selectableItems).map(([k, v]) => ({ title: k, body: v })) });
  return { title, summary: description ?? null, blocks };
}

function parseWhenBranches(src) {
  const out = {};
  const re = /"([A-Za-z_]+)"\s*->\s*listOf\(/g;
  let m;
  while ((m = re.exec(src))) {
    const start = m.index + m[0].length - "listOf(".length;
    const toks = tokenize(src.slice(start));
    const ps = parser(toks);
    const list = ps.value();
    out[m[1]] = list.map(category);
  }
  return out;
}

// ---------- setupTask(R.id.x, "title", "desc", "tips") with constants ----------
function parseSetupTasks(src, consts = {}) {
  const out = [];
  const re = /setupTask\(\s*R\.id\.(\w+)\s*,/g;
  let m;
  while ((m = re.exec(src))) {
    const toks = tokenize(src.slice(m.index + m[0].length));
    const ps = parser(toks);
    const resolve = (v) => (v && v.ref ? consts[v.ref] ?? "" : v);
    const read = () => {
      let v = resolve(ps.primary ? null : null);
      return v;
    };
    void read;
    // value() handles "+" concatenation, but refs come back as objects; re-run with substitution.
    const vals = [];
    for (let k = 0; k < 3; k++) {
      let acc = "";
      for (;;) {
        const t = ps.next();
        acc += t.t === "str" ? t.v : t.t === "id" ? consts[t.v] ?? "" : "";
        const nx = ps.peek();
        if (nx && nx.v === "+") { ps.next(); continue; }
        break;
      }
      vals.push(acc);
      if (ps.peek() && ps.peek().v === ",") ps.next();
    }
    out.push({ id: m[1], title: vals[0], description: vals[1], tips: vals[2] });
  }
  return out;
}

function stringConst(src, name) {
  const m = new RegExp(`${name}\\s*=\\s*`).exec(src);
  if (!m) return "";
  const toks = tokenize(src.slice(m.index + m[0].length));
  let acc = ""; let p = 0;
  for (;;) { const t = toks[p++]; if (t.t === "str") acc += t.v; if (toks[p] && toks[p].v === "+") { p++; continue; } break; }
  return acc;
}

function listConst(src, name) {
  const m = new RegExp(`val ${name}\\s*=\\s*listOf\\(`).exec(src);
  const toks = tokenize(src.slice(m.index + m[0].length - "listOf(".length));
  return parser(toks).value();
}

const read = (f) => fs.readFileSync(path.join(dir, f), "utf8");

const service = parseWhenBranches(read("ServiceDetailActivity.kt"));
const olq = parseWhenBranches(read("OLQActivity.kt").replace("return listOf(", '"OLQ" -> listOf('));
const gto = read("GroundTasksActivity.java");
const out = {
  service,
  olq: olq.OLQ ?? [],
  procedure: parseSetupTasks(read("ProcedureActivity.java")),
  psychology: parseSetupTasks(read("PsychologyActivity.java")),
  gto: parseSetupTasks(gto, { GTO_RULES: stringConst(gto, "GTO_RULES") }),
  lecturette: {
    high: listConst(read("LecturetteTopicsActivity.kt"), "highLevel"),
    moderate: listConst(read("LecturetteTopicsActivity.kt"), "moderateLevel"),
    low: listConst(read("LecturetteTopicsActivity.kt"), "lowLevel"),
  },
};
fs.writeFileSync(outFile, JSON.stringify(out, null, 2));
const counts = Object.fromEntries(Object.entries(out.service).map(([k, v]) => [k, v.length]));
console.log("service", counts, "olq", out.olq.length, "procedure", out.procedure.length, "psychology", out.psychology.length, "gto", out.gto.length);
