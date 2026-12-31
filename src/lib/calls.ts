import crypto from "node:crypto";
import { listAccounts, listCallers } from "@/lib/accounts";
import { earnDirect, earnUndo } from "@/lib/earn";
import type { Entry } from "@/lib/lead-file";
import { findByColumn, insertRows, readRows, upsertByClientId, type Row } from "@/lib/n8n";
import { REVENUE_TABLE } from "@/lib/revenue";
import { TRADE_TEMPLATES } from "@/lib/trade-templates";

// Ashish Team v8.6 (1 Jan 2027): telecallers. The admin gives names and numbers, the telecaller calls them from the app and writes down what
// came out. A finished trade is paid like a trade of an agent (same amount, same earnings table). Nothing here touches the Telegram clients.
// Everything is kept in memory and every change is written to the tables first.
const LEADS = "xqJ7jtaxNzlYbmnv", CALLS = "tP5JCRZYXaH48S4Z", IST = 5.5 * 3600 * 1000, DAY = 86400000;
const dayOf = (t: number) => new Date(t + IST).toISOString().slice(0, 10);
const same = (a: string, b: string) => a.trim().toLowerCase() === b.trim().toLowerCase();

export type Status = "new" | "noanswer" | "later" | "interested" | "done" | "notint" | "wrong";
export const RESULTS = ["done", "interested", "later", "noanswer", "notint", "wrong"] as const;
export type Result = typeof RESULTS[number];
export type Lead = { id: string; name: string; phone: string; info: string; app: string; caller: string; status: Status; note: string; next: number; calls: number; last: number; added: number; batch: string };
/** "undo" = the admin reopened a done trade: no call, it only takes that trade away again. */
export type Call = { t: number; caller: string; lead: string; name: string; phone: string; result: Result | "undo"; app: string; note: string };
/** The tabs of the telecaller's list. */
export const TABS: Record<string, Status[]> = { call: ["new", "noanswer"], follow: ["later"], interested: ["interested"], done: ["done"], closed: ["notint", "wrong"] };
const g = globalThis as unknown as { __leads?: Map<string, Lead>; __leadsLoad?: Promise<Map<string, Lead>>; __calls?: Call[]; __callsLoad?: Promise<Call[]>; __callRun?: Promise<unknown>; __callSeen?: Map<string, number>; __callSet?: CallSet };

const lead = (r: Row): Lead => ({ id: String(r.client_id), name: String(r.name || ""), phone: String(r.phone || ""), info: String(r.info || ""), app: String(r.app || ""), caller: String(r.caller || ""), status: (String(r.status || "new")) as Status, note: String(r.note || ""), next: Date.parse(String(r.next_at || "")) || 0, calls: Number(r.calls) || 0, last: Date.parse(String(r.last_at || "")) || 0, added: Date.parse(String(r.added_at || "")) || 0, batch: String(r.batch || "") });
async function leads(): Promise<Map<string, Lead>> {
  if (g.__leads) return g.__leads;
  return (g.__leadsLoad ||= readRows(LEADS, { max: 100000, pageSize: 250, sortBy: "id:asc" }).then(l => (g.__leads = new Map(l.filter(r => r.client_id && String(r.status) !== "gone").map(r => [String(r.client_id), lead(r)])))).finally(() => { g.__leadsLoad = undefined; }));
}
/** The calls of the last 100 days. */
async function calls(): Promise<Call[]> {
  if (g.__calls) return g.__calls;
  return (g.__callsLoad ||= readRows(CALLS, { max: 100000, pageSize: 250, sortBy: "id:asc", filter: { type: "and", filters: [{ columnName: "at", condition: "gte", value: new Date(Date.now() - 100 * DAY).toISOString() }] } }).then(l => (g.__calls = l.map(r => ({ t: Date.parse(String(r.at)) || 0, caller: String(r.caller || ""), lead: String(r.lead || ""), name: String(r.name || ""), phone: String(r.phone || ""), result: String(r.result) as Call["result"], app: String(r.app || ""), note: String(r.note || "") })).sort((a, b) => a.t - b.t))).finally(() => { g.__callsLoad = undefined; }));
}
function line<T>(f: () => Promise<T>): Promise<T> { const p = (g.__callRun || Promise.resolve()).catch(() => undefined).then(f); g.__callRun = p.catch(() => undefined); return p; }
async function tries<T>(f: () => Promise<T>): Promise<T> { for (let i = 0; ; i++) try { return await f(); } catch (e) { if (i >= 2) throw e; await new Promise(r => setTimeout(r, 700 * (i + 1))); } }
const iso = (t: number) => t ? new Date(t).toISOString() : "";
/** Saved first, then in memory. */
async function put(l: Lead, c: Partial<Lead>, by: string) {
  const n = { ...l, ...c };
  await tries(() => upsertByClientId(LEADS, l.id, { status: n.status, caller: n.caller, app: n.app, note: n.note, next_at: iso(n.next), calls: String(n.calls), last_at: iso(n.last), updated_by: by.slice(0, 40) }));
  Object.assign(l, c);
}
async function each<T>(l: T[], f: (x: T) => Promise<unknown>) { let bad = 0; for (let i = 0; i < l.length; i += 12) await Promise.all(l.slice(i, i + 12).map(x => f(x).catch(() => { bad++; }))); return bad; }

// ---------- what the telecaller says and how much he should call ----------

export type CallSet = { script: string; message: string; target: number };
const SET: CallSet = {
  script: "Namaste {name} ji, main {caller}, XeroCode team se.\nAapka {app} account active karne ke liye call kiya hai. Kya abhi 2 minute baat ho sakti hai?\nPhone par hi step by step sab bata diya jayega.",
  message: "Namaste {name} ji, main {caller}, XeroCode team se. Aapko {app} account ke liye call kiya tha. Jab free ho to yahan reply kar dijiye.", target: 100 };
const text = (v: unknown, n: number) => String(v ?? "").replace(/\r/g, "").replace(/[\u0000-\u0009\u000b-\u001f]/g, " ").trim().slice(0, n);
export async function callSet(): Promise<CallSet> {
  if (g.__callSet) return g.__callSet;
  const r = await findByColumn(REVENUE_TABLE, "client_id", "call_set"); let v: any = null; try { v = r ? JSON.parse(String(r.value)) : null; } catch { }
  return (g.__callSet = { script: v?.script || SET.script, message: v?.message || SET.message, target: Number(v?.target) || SET.target });
}
export async function saveCallSet(v: any, by: string): Promise<CallSet> {
  const o = await callSet(), n = Math.round(Number(v.target));
  const s = { script: v.script === undefined ? o.script : text(v.script, 1500) || SET.script, message: v.message === undefined ? o.message : text(v.message, 600) || SET.message, target: n >= 1 && n <= 1000 ? n : o.target };
  await upsertByClientId(REVENUE_TABLE, "call_set", { value: JSON.stringify(s), updated_by: by }); return (g.__callSet = s);
}
export const callApps = () => TRADE_TEMPLATES.map(t => ({ key: t.key, name: t.name }));
const okApp = (k: string) => TRADE_TEMPLATES.some(t => t.key === k);

// ---------- online ----------

const seenMap = () => (g.__callSeen ||= new Map<string, number>());
export const seeCaller = (name: string) => { seenMap().set(name.toLowerCase(), Date.now()); };

// ---------- the telecaller ----------

const rank = (a: Lead, b: Lead) => Number(a.status === "noanswer") - Number(b.status === "noanswer") || (a.status === "noanswer" ? a.last - b.last : a.added - b.added);
function sorted(l: Lead[], tab: string) { return l.sort(tab === "call" ? rank : tab === "follow" ? (a, b) => a.next - b.next : (a, b) => b.last - a.last); }
export type Sum = { calls: number; talked: number; interested: number; done: number };
const sum = (l: Call[]): Sum => { const n = (...k: Call["result"][]) => l.filter(c => k.includes(c.result)).length; return { calls: l.length - n("undo"), talked: l.length - n("undo", "noanswer", "wrong"), interested: n("interested"), done: n("done") - n("undo") }; };
const between = (l: Call[], r: { from: string; to: string }) => l.filter(c => { const d = dayOf(c.t); return d >= r.from && d <= r.to; });

export async function callerView(name: string, o: { tab: string; q: string; r: { from: string; to: string } }) {
  const [all, log, set, names] = await Promise.all([leads(), calls(), callSet(), listCallers()]), now = Date.now(), mine = [...all.values()].filter(l => same(l.caller, name)), today = dayOf(now);
  const n = Object.fromEntries(Object.entries(TABS).map(([k, s]) => [k, mine.filter(l => s.includes(l.status)).length]));
  const q = o.q.trim().toLowerCase(), digits = q.replace(/\D/g, ""), found = q ? mine.filter(l => l.name.toLowerCase().includes(q) || digits.length >= 3 && l.phone.includes(digits)) : mine.filter(l => (TABS[o.tab] || TABS.call).includes(l.status));
  const due = mine.filter(l => l.status === "later" && l.next <= now).sort((a, b) => a.next - b.next), first = sorted(mine.filter(l => TABS.call.includes(l.status)), "call");
  const own = log.filter(c => same(c.caller, name)), day = names.map(x => ({ x, n: sum(between(log.filter(c => same(c.caller, x)), { from: today, to: today })) })).sort((a, b) => b.n.done - a.n.done || b.n.calls - a.n.calls);
  return { name, now, n, due: due.length, next: [...due, ...first].slice(0, 30), alarms: mine.filter(l => l.status === "later" && l.next > now).sort((a, b) => a.next - b.next).slice(0, 20).map(l => ({ id: l.id, name: l.name, t: l.next })), list: sorted(found, q ? "" : o.tab).slice(0, 400), found: found.length,
    today: sum(between(own, { from: today, to: today })), p: sum(between(own, o.r)), from: o.r.from, to: o.r.to, place: day.findIndex(d => same(d.x, name)) + 1, of: names.length, set, apps: callApps() };
}
/** What came out of one call. Trade done is paid at once, only one time per person. */
export function saveCall(name: string, b: any): Promise<string> {
  return line(async () => {
    const l = (await leads()).get(String(b.id || "")), result = String(b.result || "") as Result, now = Date.now();
    if (!l || !same(l.caller, name)) return "This number is not in your list any more";
    if (!RESULTS.includes(result)) return "Choose what came out of the call";
    if (l.status === "done") return "This trade is already done";
    const app = String(b.app || l.app), note = text(b.note, 300) || l.note, next = Number(b.next) || 0;
    if (result === "done" && !okApp(app)) return "Choose the app of the trade";
    if (result === "later" && !(next > now - 60000 && next < now + 60 * DAY)) return "Choose when to call again";
    const log = await calls(), c: Call = { t: now, caller: l.caller, lead: l.id, name: l.name, phone: l.phone, result, app: result === "done" ? app : l.app, note: text(b.note, 300) };
    if (result === "done") await earnDirect(callChat(l.id), l.name || l.phone, app, l.caller, "By phone call");
    await put(l, { status: result, app: okApp(app) ? app : l.app, note, next: result === "later" ? next : 0, calls: l.calls + 1, last: now }, name);
    await tries(() => insertRows(CALLS, [{ at: iso(now), caller: c.caller, lead: c.lead, name: c.name, phone: c.phone, result, app: c.app, note: c.note }]));
    log.push(c); console.log(`[calls] ${name} ${l.id} ${result}`); return "";
  });
}
export const callChat = (id: string) => "call:" + id;
/** Every call in these dates, day by day. */
export async function callsIn(name: string, r: { from: string; to: string }) {
  const l = between(await calls(), r).filter(c => !name || same(c.caller, name)), days = new Map<string, Call[]>();
  for (const c of l) { const d = dayOf(c.t); days.set(d, [...(days.get(d) || []), c]); }
  return { p: sum(l), days: [...days].map(([day, m]) => ({ day, ...sum(m) })).sort((a, b) => a.day < b.day ? 1 : -1), list: l.slice().reverse() };
}

// ---------- the admin ----------

export async function callersView(r: { from: string; to: string }) {
  const [all, log, set, acc] = await Promise.all([leads(), calls(), callSet(), listAccounts()]), l = [...all.values()], inside = between(log, r), now = Date.now();
  const callers = acc.filter(a => a.kind === "caller").map(a => { const m = l.filter(x => same(x.caller, a.name)), last = seenMap().get(a.name.toLowerCase()) || 0;
    return { name: a.name, active: a.active, online: now - last < 90000, last, n: Object.fromEntries(Object.entries(TABS).map(([k, s]) => [k, m.filter(x => s.includes(x.status)).length])), all: m.length, due: m.filter(x => x.status === "later" && x.next <= now).length, p: sum(inside.filter(c => same(c.caller, a.name))) }; })
    .sort((a, b) => b.p.done - a.p.done || b.p.calls - a.p.calls || a.name.localeCompare(b.name));
  const by = new Map<string, Lead[]>(); for (const x of l) if (x.batch) by.set(x.batch, [...(by.get(x.batch) || []), x]);
  const batches = [...by].map(([id, m]) => ({ id, t: m[0].added, all: m.length, left: m.filter(x => x.calls === 0).length, done: m.filter(x => x.status === "done").length, app: m[0].app })).sort((a, b) => b.t - a.t).slice(0, 6);
  return { now, callers, free: l.filter(x => !x.caller && x.status !== "done").length, sum: sum(inside), batches, set, apps: callApps(), from: r.from, to: r.to };
}
/** How many of these numbers are new. */
export async function known(list: Entry[]) { const have = new Set([...(await leads()).values()].map(l => l.phone)); return list.filter(e => !have.has(e.phone)); }
/** Gives new numbers to the chosen telecallers, one after the other, so everybody gets the same number of them. */
export function addLeads(list: Entry[], app: string, to: string[], by: string) {
  return line(async () => {
    const all = await leads(), fresh = await known(list), t = Date.now(), batch = iso(t), counts: Record<string, number> = {};
    const made = fresh.map((e, i): Lead => ({ id: "c" + crypto.randomBytes(9).toString("hex"), ...e, app: okApp(app) ? app : "", caller: to.length ? to[i % to.length] : "", status: "new", note: "", next: 0, calls: 0, last: 0, added: t + i, batch }));
    let saved = 0;
    for (let i = 0; i < made.length; i += 200) {
      const part = made.slice(i, i + 200);
      try { await insertRows(LEADS, part.map(l => ({ client_id: l.id, name: l.name, phone: l.phone, info: l.info, app: l.app, caller: l.caller, status: l.status, note: "", next_at: "", calls: "0", last_at: "", added_at: iso(l.added), batch, updated_by: by.slice(0, 40) }))); }
      catch (e) { console.log("[calls] add " + (e instanceof Error ? e.message : e)); break; }
      for (const l of part) { all.set(l.id, l); counts[l.caller] = (counts[l.caller] || 0) + 1; } saved += part.length;
    }
    console.log(`[calls] ${saved} numbers added by ${by}`);
    return { added: saved, failed: made.length - saved, old: list.length - fresh.length, counts };
  });
}
/** what: "new" = not called yet, "open" = everything that is not finished. n = 0: all of them. */
export function moveLeads(from: string, to: string[], what: string, n: number, by: string) {
  return line(async () => {
    const l = [...(await leads()).values()].filter(x => same(x.caller, from) && (what === "new" ? x.status === "new" : !["done", "notint", "wrong"].includes(x.status))).sort(rank), part = n > 0 ? l.slice(0, n) : l;
    const bad = await each(part.map((x, i) => ({ x, i })), ({ x, i }) => put(x, { caller: to.length ? to[i % to.length] : "" }, by));
    console.log(`[calls] ${part.length - bad} numbers from ${from || "(nobody)"} to ${to.join(", ") || "(nobody)"} by ${by}`);
    return { moved: part.length - bad, failed: bad };
  });
}
/** A wrong list: only the numbers nobody has called yet go away. */
export function dropBatch(batch: string, by: string) {
  return line(async () => {
    const all = await leads(), l = [...all.values()].filter(x => x.batch === batch && x.calls === 0);
    const bad = await each(l, async x => { await upsertByClientId(LEADS, x.id, { status: "gone", updated_by: by }); all.delete(x.id); });
    return { removed: l.length - bad, failed: bad };
  });
}
/** A trade that was marked by mistake: back to Interested, and its money goes back too. */
export function reopenLead(id: string, by: string) {
  return line(async () => {
    const l = (await leads()).get(id); if (!l || l.status !== "done") return "This number is not done";
    await earnUndo(callChat(l.id), [l.app], by); await put(l, { status: "interested" }, by);
    const c: Call = { t: Date.now(), caller: l.caller, lead: l.id, name: l.name, phone: l.phone, result: "undo", app: l.app, note: "" }, log = await calls();
    await tries(() => insertRows(CALLS, [{ at: iso(c.t), caller: c.caller, lead: c.lead, name: c.name, phone: c.phone, result: "undo", app: c.app, note: "" }])); log.push(c); return "";
  });
}
export async function openLeads(name: string) { return [...(await leads()).values()].filter(l => same(l.caller, name) && !["done", "notint", "wrong"].includes(l.status)).length; }
