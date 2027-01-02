import { findByColumn, insertRows, readRows } from "@/lib/n8n";
import { IS_AISHA } from "@/lib/brand";
import { getRules, type Away } from "@/lib/breaks";
import { listMembers } from "@/lib/team";
import { loadPayMonths, payMonthOf } from "@/lib/pay-month";
import { TRADE_HISTORY_TABLE } from "@/lib/trade-history";

// Ashish Team v6.8 (26 Dec 2026): what each agent earns per finished trade and what was taken off as a fine. Only the account of it, and
// never mixed with the wallet (that is the money for the users). One row per movement; the total is their sum.
const TABLE = "HM8cLFtJ4PcDx3aH", MOVES = "MSWKgXOUSImPNMxJ";
const IST = 5.5 * 3600 * 1000;
const dayOf = (t: number) => new Date(t + IST).toISOString().slice(0, 10);
const same = (a: string, b: string) => a.trim().toLowerCase() === b.trim().toLowerCase();
export type Earn = { t: number; member: string; kind: "trade" | "undo" | "fine"; amount: number; app: string; chatId: string; user: string; note: string; by: string };
const g = globalThis as unknown as { __earn?: Earn[]; __earnLoad?: Promise<Earn[]>; __earnRun?: Promise<unknown> };

async function rows(): Promise<Earn[]> {
  if (g.__earn) return g.__earn;
  return (g.__earnLoad ||= readRows(TABLE, { max: 50000, pageSize: 250 }).then(l => (g.__earn = l.map(x => ({ t: Date.parse(String(x.at)) || 0, member: String(x.member || ""), kind: String(x.kind) as Earn["kind"], amount: Number(x.amount) || 0, app: String(x.app || ""), chatId: String(x.chat_id || ""), user: String(x.user_name || ""), note: String(x.note || ""), by: String(x.by_name || "") })).sort((a, b) => a.t - b.t))).finally(() => { g.__earnLoad = undefined; }));
}
async function add(list: Earn[]) {
  if (!list.length) return;
  const all = await rows(), out = list.map(m => ({ at: new Date(m.t).toISOString(), member: m.member, kind: m.kind, amount: m.amount, app: m.app, chat_id: m.chatId, user_name: m.user.slice(0, 80), note: m.note.slice(0, 200), by_name: m.by.slice(0, 40) }));
  for (let i = 0; ; i++) {
    try { await insertRows(TABLE, out); break; }
    catch (e) { if (i >= 4) { console.log(`[earn] NOT SAVED ${JSON.stringify(out)}: ${e instanceof Error ? e.message : e}`); throw e; } await new Promise(r => setTimeout(r, 2000 * (i + 1))); }
  }
  all.push(...list);
}
/** One after the other, so the same trade is never counted twice. */
function line<T>(f: () => Promise<T>): Promise<T> { const p = (g.__earnRun || Promise.resolve()).catch(() => undefined).then(f); g.__earnRun = p.catch(() => undefined); return p; }

/** Who gets how much. why: how the chat left the one who paid ("away" = he was gone without asking). */
export function split(r: { trade: number; payer: number }, payer: string, closer: string, why: string): { payer: number; closer: number } {
  if (!payer || same(payer, closer) || why === "away") return { payer: 0, closer: r.trade };
  return { payer: r.payer, closer: r.trade - r.payer };
}

// 2 Jan 2027: a trade the admin rejected. Its money is gone, and a right trade after that is paid like a new one.
const REJECTED = "Rejected by the admin";
const lastReject = (all: Earn[], chatId: string, app: string) => all.reduce((t, x) => x.kind === "undo" && x.chatId === chatId && x.app === app && x.note.startsWith(REJECTED) && x.t > t ? x.t : t, 0);
export async function rejectedAt(chatId: string, app: string) { return IS_AISHA ? 0 : lastReject(await rows(), chatId, app); }
export function earnReject(chatId: string, app: string, by: string): Promise<{ member: string; amount: number }[]> {
  return line(async () => {
    const all = await rows(), t = Date.now(), sum = new Map<string, Earn & { total: number }>();
    for (const x of all) if (x.chatId === chatId && x.app === app && x.kind !== "fine") { const k = x.member.toLowerCase(), o = sum.get(k); sum.set(k, { ...x, total: (o?.total || 0) + x.amount }); }
    const out = [...sum.values()].filter(x => x.total > 0).map((x): Earn => ({ t, member: x.member, kind: "undo", amount: -x.total, app, chatId, user: x.user, note: `${REJECTED}: the trade was not complete`, by }));
    await add(out); return out.map(x => ({ member: x.member, amount: -x.amount }));
  });
}

/** Trade Done pressed by an agent. 1 Jan 2027, the admin: one user is paid once per app, to who did it first, however often he is reopened and by whom. */
export function earnDone(chatId: string, user: string, apps: string[], closer: string) {
  if (IS_AISHA) return Promise.resolve();
  return line(async () => {
    const all = await rows(), r = await getRules();
    const todo = apps.filter(app => !all.some(x => x.chatId === chatId && x.app === app && x.kind === "trade" && x.t > lastReject(all, chatId, app)));
    if (!todo.length || !r.trade) return;
    const eq = { type: "and", filters: [{ columnName: "client_id", condition: "eq", value: chatId }] };
    const [history, moves, members] = await Promise.all([readRows(TRADE_HISTORY_TABLE, { max: 200, filter: eq }), readRows(MOVES, { max: 200, filter: eq }), listMembers()]);
    const t = Date.now(), out: Earn[] = [];
    for (const app of todo) {
      if (history.some(h => String(h.event) === "done" && String(h.campaign) === app && Date.parse(String(h.at)) < t - 60000 && Date.parse(String(h.at)) > lastReject(all, chatId, app))) { console.log(`[earn] ${chatId} ${app}: was Done before, not paid again`); continue; }
      const paid = history.filter(h => String(h.event) === "payment_sent" && String(h.campaign) === app).sort((a, b) => Date.parse(String(b.at)) - Date.parse(String(a.at)))[0];
      const payer = paid ? members.find(m => same(m.name, String(paid.by || "")))?.name || "" : "";
      const left = payer ? moves.filter(m => same(String(m.from_member || ""), payer) && Date.parse(String(m.at)) >= Date.parse(String(paid.at))).sort((a, b) => Date.parse(String(a.at)) - Date.parse(String(b.at)))[0] : undefined;
      const s = split(r, payer, closer, String(left?.why || ""));
      const row = (member: string, amount: number, note: string): Earn => ({ t, member, kind: "trade", amount, app, chatId, user, note, by: closer });
      if (s.closer > 0) out.push(row(closer, s.closer, payer && !same(payer, closer) ? `Payment by ${payer}, trade by you` : ""));
      if (s.payer > 0) out.push(row(payer, s.payer, `Payment by you, trade by ${closer}`));
    }
    await add(out);
    if (out.length) console.log(`[earn] ${chatId} ${out.map(x => `${x.member} +${x.amount} ${x.app}`).join(", ")}`);
  });
}
/** v8.6: a trade of a telecaller, done by phone. Paid like every trade, once per person and app. */
export function earnDirect(chatId: string, user: string, app: string, who: string, note: string) {
  if (IS_AISHA) return Promise.resolve();
  return line(async () => {
    const all = await rows(), r = await getRules();
    if (!r.trade || all.filter(x => x.chatId === chatId && x.kind !== "fine").reduce((n, x) => n + x.amount, 0) > 0) return;
    await add([{ t: Date.now(), member: who, kind: "trade", amount: r.trade, app, chatId, user, note, by: who }]);
    console.log(`[earn] ${chatId} ${who} +${r.trade} ${app}`);
  });
}
/** Only a telecaller's call that the admin reopens: the money of that trade goes back too. */
export function earnUndo(chatId: string, apps: string[], by: string) {
  if (IS_AISHA) return Promise.resolve();
  return line(async () => {
    const all = await rows(), t = Date.now(), out: Earn[] = [];
    for (const app of apps) {
      const sum = new Map<string, Earn & { total: number }>();
      for (const x of all) if (x.chatId === chatId && x.app === app && x.kind !== "fine") { const k = x.member.toLowerCase(), o = sum.get(k); sum.set(k, { ...x, total: (o?.total || 0) + x.amount }); }
      for (const x of sum.values()) if (x.total > 0) out.push({ t, member: x.member, kind: "undo", amount: -x.total, app, chatId, user: x.user, note: "Trade was reopened by the admin", by });
    }
    await add(out);
  });
}
export function addFine(a: Away, by: string) {
  const mins = Math.max(1, Math.round((a.to - a.from) / 60000));
  return line(() => add([{ t: Date.now(), member: a.name, kind: "fine", amount: -a.amount, app: "", chatId: "", user: "", note: `Offline ${mins} min without permission`, by }]));
}

export function totals(list: Earn[], now = Date.now()) {
  const day = dayOf(now), month = payMonthOf(day), z = () => ({ made: 0, cut: 0, trades: 0 }), t = z(), m = z();
  for (const x of list) {
    const d = dayOf(x.t);
    for (const [o, on] of [[t, d === day], [m, d >= month.from && d <= month.to]] as const) if (on) { if (x.kind === "fine") o.cut -= x.amount; else { o.made += x.amount; o.trades += x.kind === "undo" ? -1 : 1; } }
  }
  return { today: t, month: m };
}
export async function earningsOf(name: string, n = 200) { await loadPayMonths(); const l = (await rows()).filter(x => same(x.member, name)); return { ...totals(l), moves: l.slice(-n).reverse() }; }

// ---------- v8.1: any day, month or dates, and how the sum is made ----------
export type EarnPart = { rs: number; n: number; shared: boolean };
export type EarnSum = { made: number; cut: number; trades: number; parts: EarnPart[] };
/** 94 trades x 25 + 1 shared x 7. A reopened trade takes its own amount away again. */
export function earnSum(list: Earn[]): EarnSum {
  const o: EarnSum = { made: 0, cut: 0, trades: 0, parts: [] }, by = new Map<number, EarnPart>();
  for (const x of list) {
    if (x.kind === "fine") { o.cut -= x.amount; continue; }
    const n = x.kind === "undo" ? -1 : 1, rs = Math.abs(x.amount), p = by.get(rs) || { rs, n: 0, shared: false };
    o.made += x.amount; o.trades += n; p.n += n; if (x.note.startsWith("Payment by")) p.shared = true; by.set(rs, p);
  }
  o.parts = [...by.values()].filter(p => p.n).sort((a, b) => Number(a.shared) - Number(b.shared) || b.rs - a.rs);
  return o;
}
export async function earnedIn(name: string, r: { from: string; to: string }) {
  const l = (await rows()).filter(x => { const d = dayOf(x.t); return same(x.member, name) && d >= r.from && d <= r.to; }), days = new Map<string, Earn[]>();
  for (const x of l) { const d = dayOf(x.t); days.set(d, [...(days.get(d) || []), x]); }
  return { p: earnSum(l), days: [...days].map(([day, m]) => ({ day, ...earnSum(m) })).sort((a, b) => a.day < b.day ? 1 : -1), list: l.slice().reverse() };
}
