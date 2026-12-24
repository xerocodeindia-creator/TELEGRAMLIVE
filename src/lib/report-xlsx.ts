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

/** Whole team: who did how many, Angel and Choice lists, funds sent, accounts opened. */
export async function teamWorkbook(r: Range, lists: Lists, members: MemberNums[], summary: [string, number][]) {
  const done = (a: string) => lists["done:" + a] || [];
  const used = APPS.filter(([k]) => k === "angel" || k === "choice" || done(k).length);
  await fillPhones([...used.map(([k]) => done(k)), lists["payment"] || []]);
  const ms = members.map(m => [m.name, ...used.map(([k]) => m.byApp[k]?.done || 0)] as [string, ...number[]]).map(x => [...x, (x.slice(1) as number[]).reduce((a, b) => a + b, 0)] as Cell[]).filter(x => Number(x[x.length - 1]) > 0).sort((a, b) => Number(b[b.length - 1]) - Number(a[a.length - 1]));
  const sums = ["Total", ...Array.from({ length: used.length + 1 }, (_, i) => ms.reduce((s, x) => s + Number(x[i + 1]), 0))] as Cell[];
  const first: Sheet = { name: "Total", widths: [24, 14, 14, 14, 14, 14], head: [3, summary.length + 5], total: [summary.length + 6 + ms.length],
    rows: [[`Ashish Team — ${span(r)}`], [], ["What", "Count"], ...summary.map(([a, b]) => [a, b] as Cell[]), [], ["Team member", ...used.map(([, t]) => t), "Total"], ...ms, sums] };
  // The header of the second table comes after one empty row.
  first.head = [3, summary.length + 5]; first.total = [first.rows.length];
  const acc = lists["accounts"] || [];
  const accounts: Sheet = { name: "Accounts opened", widths: [6, 26, 16, 18, 10, 13, 12], head: [3], total: [acc.length + 4],
    rows: [[`Accounts opened — ${span(r)}`], [], ["No.", "Name", "Number", "App", "Task", "Date", "Time"], ...acc.map((x, i) => { const [app, task] = x.info.split(" · "); return [i + 1, x.name, x.phone, app, task || "", istDay(x.t), time(x.t)] as Cell[]; }), ["", "Total", acc.length]] };
  const funds = lists["payment"] || [];
  const f = people("Funds sent", `Funds sent — ${span(r)}`, funds, true);
  f.rows = f.rows.map((row, i) => i === 2 ? [...row, "App"] : i > 2 && i < f.rows.length - 1 ? [...row, funds[i - 3].info.split(" · ")[2] || ""] : row); f.widths!.push(12);
  return xlsx([first, ...used.map(([k, t]) => people(`${t} trades`, `${t} trades done — ${span(r)}`, done(k), true)), f, accounts]);
}

export function revenueWorkbook(r: Range, v: RevenueView) {
  const n1 = (x: number) => Math.round(x * 10) / 10, rs = (x: number) => Math.round(x);
  return xlsx([
    { name: "Total", widths: [20, 16, 14, 14, 18], head: [3], total: [v.apps.length + 4], rows: [[`Expected revenue — ${span(r)}`], [], ["App", "Accounts opened", "In report", "Will trade", "Expected Rs"], ...v.apps.map(a => [a.app, a.opened, n1(a.reported), n1(a.traded), rs(a.rs)] as Cell[]), ["Total", v.opened, n1(v.apps.reduce((s, a) => s + a.reported, 0)), n1(v.apps.reduce((s, a) => s + a.traded, 0)), rs(v.total)]] },
    { name: "Day by day", widths: [16, 18, 18], head: [1], total: [v.days.length + 2], rows: [["Date", "Accounts opened", "Expected Rs"], ...v.days.map(d => [d.d, d.opened, rs(d.rs)] as Cell[]), ["Total", v.opened, rs(v.total)]] },
  ]);
}
