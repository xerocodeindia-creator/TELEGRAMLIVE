import zlib from "node:zlib";

// Ashish Team v8.6 (1 Jan 2027): names and numbers for the telecallers, from pasted text, a CSV file or an Excel file (.xlsx).
export type Entry = { name: string; phone: string; info: string };

/** An Indian mobile number in any way of writing it, or "". */
export function phoneOf(v: string): string {
  let s = v.trim(); if (!s || !/^[\d\s()+.\-Ee]+$/.test(s)) return "";
  if (/^\d(\.\d+)?[eE]\+?\d+$/.test(s)) s = String(Math.round(Number(s))); // Excel shows long numbers as 9.87E+09
  s = s.replace(/\.0+$/, "").replace(/\D/g, "").replace(/^0+/, "");
  if (s.length === 12 && s.startsWith("91")) s = s.slice(2);
  return /^[6-9]\d{9}$/.test(s) ? s : "";
}
const clean = (s: string, n: number) => s.replace(/[\u0000-\u001f\u007f]/g, " ").replace(/\s+/g, " ").trim().slice(0, n);
/** One line of cells: the number, the first text is the name, other texts are kept as extra information. */
function entry(cells: string[]): Entry | null {
  const at = cells.findIndex(c => phoneOf(c)); if (at < 0) return null;
  const phone = phoneOf(cells[at]), words = cells.filter((c, i) => i !== at && /\p{L}/u.test(c)).map(c => clean(c, 80));
  return { name: clean(words[0] || "", 60), phone, info: clean(words.slice(1).join(", "), 160) };
}
/** "Ramesh 98765 43210", "9876543210 - Ramesh", "Ramesh, 9876543210, Delhi". */
function line(s: string): string[] {
  const m = /(?:\+?\s*91[\s-]*|0)?[6-9](?:[\s-]?\d){9}(?!\d)/.exec(s); if (!m || /\d/.test(s[m.index - 1] || "")) return [s];
  const rest = (x: string) => x.split(/[,;\t|]/).map(y => y.replace(/^[\s:.\-–)\]]+|[\s:\-–(\[]+$/g, "").replace(/^\d{1,5}[.)]?\s+/, ""));
  return [m[0], ...rest(s.slice(0, m.index)), ...rest(s.slice(m.index + m[0].length))];
}
const un = (s: string) => s.replace(/&#x([0-9a-f]+);/gi, (_, h) => String.fromCodePoint(parseInt(h, 16))).replace(/&#(\d+);/g, (_, d) => String.fromCodePoint(+d)).replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&quot;/g, '"').replace(/&apos;/g, "'").replace(/&amp;/g, "&");
const texts = (x: string) => un([...x.matchAll(/<t(?:\s[^>]*)?>([\s\S]*?)<\/t>/g)].map(m => m[1]).join(""));

function unzip(b: Buffer): (name: RegExp) => string[] {
  let e = b.length - 22; while (e >= 0 && b.readUInt32LE(e) !== 0x06054b50) e--; if (e < 0) throw new Error("bad file");
  const files: { name: string; data: () => string }[] = []; let at = b.readUInt32LE(e + 16), room = 80_000_000;
  for (let i = b.readUInt16LE(e + 10); i > 0 && b.readUInt32LE(at) === 0x02014b50; i--) {
    const how = b.readUInt16LE(at + 10), size = b.readUInt32LE(at + 20), n = b.readUInt16LE(at + 28), head = b.readUInt32LE(at + 42), name = b.toString("utf8", at + 46, at + 46 + n);
    files.push({ name, data: () => { const s = head + 30 + b.readUInt16LE(head + 26) + b.readUInt16LE(head + 28), z = b.subarray(s, s + size), o = how === 0 ? z : zlib.inflateRawSync(z, { maxOutputLength: room }); room -= o.length; return o.toString("utf8"); } });
    at += 46 + n + b.readUInt16LE(at + 30) + b.readUInt16LE(at + 32);
  }
  return re => files.filter(f => re.test(f.name)).sort((x, y) => x.name.localeCompare(y.name, "en", { numeric: true })).map(f => f.data());
}
function sheetRows(b: Buffer): string[][] {
  const get = unzip(b), shared = get(/^xl\/sharedStrings\.xml$/).flatMap(x => [...x.matchAll(/<si>([\s\S]*?)<\/si>/g)].map(m => texts(m[1]))), out: string[][] = [];
  for (const x of get(/^xl\/worksheets\/sheet\d+\.xml$/)) for (const r of x.matchAll(/<row\b[^>]*>([\s\S]*?)<\/row>/g)) {
    out.push([...r[1].matchAll(/<c\b([^>]*?)(?:\/>|>([\s\S]*?)<\/c>)/g)].map(c => { const body = c[2] || ""; if (/t="inlineStr"/.test(c[1])) return texts(body); const v = /<v>([\s\S]*?)<\/v>/.exec(body)?.[1] ?? ""; return /t="s"/.test(c[1]) ? shared[+v] || "" : un(v); }));
    if (out.length > 40000) return out;
  }
  return out;
}
/** Everything with a number in it; the same number only once. lines = how many lines had something in them. */
export function readLeads(text: string, file?: Buffer): { list: Entry[]; lines: number; twice: number } {
  let rows: string[][];
  if (file && file.length > 4 && file.readUInt32LE(0) === 0x04034b50) rows = sheetRows(file);
  else rows = (file ? file.toString("utf8").replace(/^\ufeff/, "") : text).split(/\r?\n/).map(l => l.replace(/"/g, "")).map(l => { const c = l.split(/[,;\t]/); return c.some(x => phoneOf(x)) ? c : line(l); });
  rows = rows.filter(r => r.some(c => c.trim())); const seen = new Set<string>(), list: Entry[] = []; let twice = 0;
  for (const r of rows) { const e = entry(r); if (!e) continue; if (seen.has(e.phone)) { twice++; continue; } seen.add(e.phone); list.push(e); }
  return { list, lines: rows.length, twice };
}
