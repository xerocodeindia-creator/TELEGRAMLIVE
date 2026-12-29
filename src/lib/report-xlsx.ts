import type { Row } from "@/lib/n8n";
import { n8nConfig, readRows } from "@/lib/n8n";
import { istDay, type Range } from "@/lib/admin-data";
import type { ListRow } from "@/lib/admin-stats";
import type { RevenueView } from "@/lib/revenue";
import { xlsx, type Cell, type Sheet } from "@/lib/xlsx";

// Ashish Team v4.0 (25 Dec 2026): Excel files for the admin. Counts are the same lists the app shows, so app and Excel always agree.
type Lists = Record<string, ListRow[]>;
type MemberNums = { name: string; byApp: Record<string, { payment: number; done: number; notInt: number }> };
const APPS: [string, string][] = [["angel", "Angel"], ["choice", "Choice"], ["hdfc", "HDFC"], ["other", "Other"]];
const IST = 5.5 * 3600 * 1000;
const time = (t: number) => { const d = new Date(t + IST), h = d.getUTCHours(); return `${h % 12 || 12}:${String(d.getUTCMinutes()).padStart(2, "0")} ${h < 12 ? "AM" : "PM"}`; };
const span = (r: Range) => r.from === r.to ? r.from : `${r.from} to ${r.to}`;

/** Trades of people who are not in the loaded clients (older leads): get their numbers, so no phone stays empty. */
export async function fillPhones(lists: ListRow[][]) {
  const need = [...new Set(lists.flat().filter(x => !x.phone && /^\d+$/.test(x.id)).map(x => x.id))].slice(0, 1000);
  const got = new Map<string, string>();
  for (let i = 0; i < need.length; i += 40) {
    const rows = await readRows(n8nConfig().tables.clients, { filter: { type: "or", filters: need.slice(i, i + 40).map(value => ({ columnName: "client_id", condition: "eq", value })) }, max: 1000 }).catch(() => [] as Row[]);
    for (const c of rows) got.set(String(c.client_id), String(c.phone_number || "").replace(/\D/g, "").replace(/^91(?=\d{10}$)/, ""));
  }
  for (const x of lists.flat()) if (!x.phone && got.has(x.id)) x.phone = got.get(x.id)!;
}

function people(name: string, title: string, rows: ListRow[], by = false): Sheet {
  const head: Cell[] = ["No.", "Name", "Number", "Date", "Time", ...(by ? ["Team member"] : [])];
  return { name, widths: [6, 26, 16, 13, 12, 18], head: [3], total: [rows.length + 4],
    rows: [[title], [], head, ...rows.map((x, i) => [i + 1, x.name, x.phone, istDay(x.t), time(x.t), ...(by ? [x.info.split(" · ")[1] || ""] : [])] as Cell[]), ["", "Total", rows.length]] };
}

/** One member: Total sheet, then every app on its own sheet (Angel and Choice always, HDFC / Other when used). */
export async function memberWorkbook(name: string, r: Range, lists: Lists) {
  const of = (ev: string, app: string) => lists[`member:${name}:${ev}:${app}`] || [];
  const apps = APPS.filter(([k]) => k === "angel" || k === "choice" || of("done", k).length);
  await fillPhones(apps.map(([k]) => of("done", k)));
  const n = (ev: string) => APPS.reduce((s, [k]) => s + of(ev, k).length, 0);
  const total: Sheet = { name: "Total", widths: [20, 14, 14, 16], head: [3], total: [apps.length + 4],
    rows: [[`${name} — ${span(r)}`], [], ["App", "Trade done", "Funds sent", "Not interested"], ...apps.map(([k, t]) => [t, of("done", k).length, of("payment", k).length, of("notInt", k).length] as Cell[]), ["Total", n("done"), n("payment"), n("notInt")]] };
  return xlsx([total, ...apps.map(([k, t]) => people(t, `${name} — ${t} trades done — ${span(r)}`, of("done", k)))]);
}

/** Exactly one list, nothing else. Accounts get their app, and a total per app at the end. */
export async function listWorkbook(title: string, key: string, r: Range, list: ListRow[]) {
  const rows = list.map(x => ({ ...x }));
  await fillPhones([rows]);
  const acc = key === "accounts" || key.startsWith("app:") || key.startsWith("task:"), lead = key === "leads";
  const part = (x: ListRow, i: number) => x.info.split(" · ")[i] || "";
  const last = acc ? "App" : lead ? "" : "Detail";
  const out: Cell[][] = [[`${title} — ${span(r)}`], [], ["No.", "Name", "Number", ...(last ? [last] : []), "Date", "Time"]];
  rows.forEach((x, i) => out.push([i + 1, x.name, x.phone, ...(last ? [acc ? part(x, 0) : x.info.replace(/ · /g, ", ")] : []), x.t ? istDay(x.t) : "", x.t ? time(x.t) : ""]));
  const total: number[] = [], add = (a: string, n: number) => { out.push(["", a, n]); total.push(out.length); };
  if (key === "accounts") { const n = new Map<string, number>(); for (const x of rows) n.set(part(x, 0), (n.get(part(x, 0)) || 0) + 1); out.push([]); for (const [a, c] of n) add(a, c); }
  add("Total", rows.length);
  return xlsx([{ name: title.slice(0, 31) || "List", widths: [6, 28, 16, last === "Detail" ? 34 : 18, 13, 12], head: [3], total, rows: out }]);
}

/** Whole team, trades only: first sheet = who did how many (most first), second = every member in his own columns with
 *  name, number, app and date. */
export async function teamWorkbook(r: Range, lists: Lists, members: MemberNums[]) {
  const of = (m: string, a: string) => lists[`member:${m}:done:${a}`] || [];
  const used = APPS.filter(([k]) => k === "angel" || k === "choice" || members.some(m => of(m.name, k).length));
  const all = members.map(m => ({ name: m.name, n: used.map(([k]) => of(m.name, k).length), rows: used.flatMap(([k, t]) => of(m.name, k).map(x => ({ x, app: t }))) }))
    .map(m => ({ ...m, total: m.n.reduce((a, b) => a + b, 0) })).sort((a, b) => b.total - a.total || a.name.localeCompare(b.name));
  await fillPhones(all.map(m => m.rows.map(y => y.x)));
  const first: Sheet = { name: "Total", widths: [6, 22, ...used.map(() => 13), 13], head: [3], total: [all.length + 4],
    rows: [[`Team trades — ${span(r)}`], [], ["Rank", "Member", ...used.map(([, t]) => t), "Total"], ...all.map((m, i) => [i + 1, m.name, ...m.n, m.total] as Cell[]), ["", "Total", ...used.map((_, i) => all.reduce((s, m) => s + m.n[i], 0)), all.reduce((s, m) => s + m.total, 0)]] };
  // Members side by side: Name | Number | App | Date, one empty column between two members.
  const on = all.filter(m => m.total), deep = Math.max(0, ...on.map(m => m.total));
  const rows: Cell[][] = [on.flatMap(m => [`${m.name} (${m.total})`, "", "", "", null] as Cell[]), on.flatMap(() => ["Name", "Number", "App", "Date", null] as Cell[])];
  for (let i = 0; i < deep; i++) rows.push(on.flatMap(m => { const y = m.rows[i]; return y ? [y.x.name, y.x.phone, y.app, istDay(y.x.t), null] as Cell[] : [null, null, null, null, null]; }));
  const side: Sheet = { name: "Member wise", widths: on.flatMap(() => [22, 14, 10, 13, 3]), head: [1, 2], rows: on.length ? rows : [["No trades done in these dates"]] };
  return xlsx([first, side]);
}

export function revenueWorkbook(r: Range, v: RevenueView) {
  const n1 = (x: number) => Math.round(x * 10) / 10, rs = (x: number) => Math.round(x);
  return xlsx([
    { name: "Total", widths: [20, 16, 14, 14, 18], head: [3], total: [v.apps.length + 4], rows: [[`Expected revenue — ${span(r)}`], [], ["App", "Accounts opened", "In report", "Will trade", "Expected Rs"], ...v.apps.map(a => [a.app, a.opened, n1(a.reported), n1(a.traded), rs(a.rs)] as Cell[]), ["Total", v.opened, n1(v.apps.reduce((s, a) => s + a.reported, 0)), n1(v.apps.reduce((s, a) => s + a.traded, 0)), rs(v.total)]] },
    { name: "Day by day", widths: [16, 18, 18], head: [1], total: [v.days.length + 2], rows: [["Date", "Accounts opened", "Expected Rs"], ...v.days.map(d => [d.d, d.opened, rs(d.rs)] as Cell[]), ["Total", v.opened, rs(v.total)]] },
  ]);
}

/** v8.0 (29 Dec 2026), the Excel page of the app: one line per trade, oldest first. what = angel | choice | split (Angel and Choice, each on
 *  its own sheet) | all (every app on one sheet). Everyone = the lists of all members together, so the totals are those of the leaderboard. */
export const TRADE_FILES = ["angel", "choice", "split", "all"];
export function tradeRows(what: string, lists: Lists, names: string[]): { x: ListRow; by: string; app: string }[] {
  const keys = what === "angel" || what === "choice" ? [":" + what] : what === "split" ? [":angel", ":choice"] : [""];
  const app = (x: ListRow) => { const a = (x.info.split(" · ")[2] || "").trim(); return !a || a.toLowerCase() === "others" ? "Other" : a.charAt(0).toUpperCase() + a.slice(1); };
  return names.flatMap(n => keys.flatMap(k => (lists[`member:${n}:done${k}`] || []).map(x => ({ x, by: n, app: app(x) })))).sort((a, b) => a.x.t - b.x.t);
}
export async function tradesWorkbook(what: string, r: Range, lists: Lists, names: string[], who: string) {
  const parts = what === "split" ? ["angel", "choice"] : [what];
  const made = parts.map(p => ({ title: p === "all" ? "All trades" : APPS.find(([k]) => k === p)![1], rows: tradeRows(p, lists, names).map(y => ({ ...y, x: { ...y.x } })) }));
  await fillPhones(made.map(m => m.rows.map(y => y.x)));
  return xlsx(made.map(({ title, rows }): Sheet => ({ name: title, widths: [6, 28, 16, 13, 12, 12, 18], head: [3], total: [rows.length + 4],
    rows: [[`${title} — ${who || "Everyone"} — ${span(r)}`], [], ["No.", "Name", "Number", "App", "Date", "Time", "Agent"],
      ...rows.map((y, i) => [i + 1, y.x.name, y.x.phone, y.app, istDay(y.x.t), time(y.x.t), y.by] as Cell[]), ["", "Total", rows.length]] })));
}
