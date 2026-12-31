import { monthName, payNow } from "@/lib/pay-month";
import { n8nConfig, readRows, type Row } from "@/lib/n8n";
import { TRADE_HISTORY_TABLE, onTrade, type TradeNote } from "@/lib/trade-history";
import { toMillis } from "@/lib/mappers";
import { TEAM_APPS, OLD_TASK3_APP, IS_AISHA } from "@/lib/brand";

/** Aarohi: Task 3 was Bajaj unless the user's completed tasks say HDFC SKY (task_3_hdfc) or task_order is v3. */
const col3Old = (c: Row) => !String(c.completed_tasks || "").includes("task_3_hdfc") && !["v3", "v4"].includes(String(c.task_order || ""));
/** Aarohi v4 (6 Dec 2026): the Task 2 slot is 5paisa Alpha. */
const col2FivePaisa = (c: Row) => !IS_AISHA && (String(c.completed_tasks || "").includes("task_2_5paisa") || String(c.task_order || "") === "v4");

// Ashish Team master admin (Aarohi): numbers for a date range in IST. 27 Nov 2026.
const IST = 5.5 * 3600 * 1000, DAY = 86400000;
export const istDay = (t: number) => new Date(t + IST).toISOString().slice(0, 10);
const dayStartUtc = (d: string) => Date.parse(d + "T00:00:00Z") - IST;

export type Range = { from: string; to: string; label: string };
export function rangeFor(key: string, from?: string, to?: string): Range {
  const today = istDay(Date.now());
  const ok = (d?: string) => !!d && /^\d{4}-\d{2}-\d{2}$/.test(d);
  // Labels in English for both apps (Ashish Team 1 Dec 2026, Team Dhruv v2.0 same day).
  const to_ = " to ";
  if (key === "custom" && ok(from) && ok(to)) return from! <= to! ? { from: from!, to: to!, label: `${from}${to_}${to}` } : { from: to!, to: from!, label: `${to}${to_}${from}` };
  if (key === "pay") { const p = payNow(from === "1" ? 1 : 0); return { from: p.from, to: p.to, label: monthName(p.month) }; } // v8.5: the month the agents are paid for
  if (key === "yesterday") { const y = istDay(Date.now() - DAY); return { from: y, to: y, label: "Yesterday" }; }
  if (key === "7d") return { from: istDay(Date.now() - 6 * DAY), to: today, label: "Last 7 days" };
  if (key === "month") return { from: today.slice(0, 8) + "01", to: today, label: "This month" };
  return { from: today, to: today, label: "Today" };
}

/** Aarohi (24 Dec 2026): the Task 3 slot holds different apps; completed_tasks says which one ("" = decide by the older rules). */
// 25 Dec 2026: 5paisa is the 3rd task; it comes first because the same user can also have Upstox as the 4th task.
const TASK3_NAME: [string, string][] = [["task_3_5paisa", "5paisa"], ["task_3_upstox", "Upstox"], ["task_3_zerodha", "Zerodha"], ["task_3_stocko", "Stocko"], ["task_3_hdfc", "HDFC SKY"]];
const task3App = (c: Row) => { if (IS_AISHA) return ""; const d = String(c.completed_tasks || ""); return TASK3_NAME.find(([k]) => d.includes(`"${k}"`))?.[1] || ""; };

const APPS = TEAM_APPS;
/** Aarohi (25 Dec 2026): the optional 4th task is Upstox, with its own date column. */
const TASK4_COL = "task_4_completed_at", TASK4_APP = "Upstox";

// Speed (28 Nov 2026): one shared data set covers every range button (this month + last 7 days), read in parallel
// (one small query per day + per task/bonus column instead of ~14 pages one after another), kept 2 min, and refreshed
// in the background (stale-while-revalidate + keep-warm ping), so Aaj / Kal / 7 din / Mahina open at once.
type Data = { from: string; at: number; clients: Row[]; history: Row[]; bonusSent: Map<string, number>; bonusTimes: Map<string, number[]>; bonusApps?: BonusSend[]; bonusRows?: Row[]; full?: number };
/** v6.0: one trade message (bonus campaign) with the app its text is about. */
export type BonusSend = { id: string; t: number; app: string };
export function messageApp(text: string): string {
  const s = text.toLowerCase();
  const hit = ([["choice", /choice/], ["angel", /angel/], ["5paisa", /5 ?paisa/], ["upstox", /upstox/], ["stocko", /stocko|stoxkart/], ["zerodha", /zerodha/], ["hdfc", /hdfc/]] as [string, RegExp][])
    .map(([k, r]) => [k, s.search(r)] as [string, number]).filter(x => x[1] >= 0).sort((a, b) => a[1] - b[1])[0];
  return hit ? hit[0] : "";
}
let data: Data | null = null;
let loadingP: Promise<Data> | null = null;

async function pool<T>(jobs: (() => Promise<T>)[], n: number): Promise<T[]> {
  const out: T[] = new Array(jobs.length);
  let i = 0;
  await Promise.all(Array.from({ length: Math.min(n, jobs.length) }, async () => { while (i < jobs.length) { const k = i++; out[k] = await jobs[k](); } }));
  return out;
}

async function readClients(from: string): Promise<Row[]> {
  const cfg = n8nConfig();
  const startIso = new Date(dayStartUtc(from)).toISOString();
  const today = istDay(Date.now());
  const filters: object[] = [];
  for (let t = dayStartUtc(from); istDay(t) <= today; t += DAY) {
    filters.push({ type: "and", filters: [
      { columnName: "createdAt", condition: "gte", value: new Date(t).toISOString() },
      { columnName: "createdAt", condition: "lt", value: new Date(t + DAY).toISOString() },
    ] });
  }
  for (const [c] of APPS) filters.push({ type: "and", filters: [{ columnName: c, condition: "gte", value: startIso }] });
  if (!IS_AISHA) filters.push({ type: "and", filters: [{ columnName: TASK4_COL, condition: "gte", value: startIso }] });
  filters.push({ type: "and", filters: [{ columnName: "bonus_status", condition: "isNotEmpty", value: null }] });
  filters.push({ type: "and", filters: [{ columnName: "assigned_to", condition: "isNotEmpty", value: null }] });
  const parts = await pool(filters.map(f => () => readRows(cfg.tables.clients, { filter: f, max: 20000 }).catch(e => { if (JSON.stringify(f).includes(TASK4_COL)) return [] as Row[]; throw e; })), 10);
  const byId = new Map<string, Row>();
  for (const rows of parts) for (const r of rows) byId.set(String(r.client_id ?? r.id), r);
  return [...byId.values()];
}

/** When each user first got the Bonus Ready message (n8n "Bonus Campaign - Log" rows, task_id bonus_campaign). 1 Dec 2026:
 *  the admin bonus numbers follow the chosen date filter, so a bonus user counts on the day the message went out. */
type Bonus = { first: Map<string, number>; all: Map<string, number[]>; apps: BonusSend[]; rows: Row[] };
// Aisha (Team Dhruv): "Bonus Campaign - Log" writes task_id "" and event_key "<chat>_out_bonus_step1_<msg id>" (both modes).
const bonusFilter = () => ({ type: "and", filters: IS_AISHA
  ? [{ columnName: "event_key", condition: "like", value: "%_out_bonus_step1_%" }, { columnName: "direction", condition: "eq", value: "outbound" }]
  : [{ columnName: "task_id", condition: "eq", value: "bonus_campaign" }, { columnName: "direction", condition: "eq", value: "outbound" }] });
function bonusOf(rows: Row[]): Bonus {
  const out = new Map<string, number>(), all = new Map<string, number[]>(), apps: BonusSend[] = [];
  for (const r of rows) {
    if (String(r.send_status || "sent") !== "sent") continue;
    const id = String(r.chat_id || r.user_id || "");
    const t = toMillis(r.event_time) || toMillis(r.createdAt);
    if (id && t && !IS_AISHA) apps.push({ id, t, app: messageApp(String(r.text || r.caption || "")) });
    if (id && t) { const l = all.get(id); if (l) l.push(t); else all.set(id, [t]); }
    if (id && t && (!out.has(id) || t < out.get(id)!)) out.set(id, t);
  }
  return { first: out, all, apps, rows };
}
async function readBonusSent(): Promise<Bonus> {
  return bonusOf(await readRows(n8nConfig().tables.messages, { filter: bonusFilter(), max: 20000 }).catch(() => [] as Row[]));
}

const monthsOf = (from: string) => { const m = new Set<string>(); for (let t = dayStartUtc(from); t <= Date.now(); t += DAY) m.add(istDay(t).slice(0, 7)); return [...m]; };
async function readAll(from: string): Promise<Data> {
  const old = data;
  // v8.0 (30 Dec 2026): only what changed since the last read (3 small reads). Before: all 22,000 clients again every 2 minutes, 8 - 14 s each
  // time, and everything else on the server waited for it. The whole table once in 30 minutes (a deleted row is noticed only there).
  if (!IS_AISHA && old?.bonusRows && old.from === from && old.full && Date.now() - old.full < 30 * 60000) {
    const d = await readNew(old, from).catch(e => { console.log("[admin-data] changes only: " + (e instanceof Error ? e.message : e)); return null; });
    if (d) return d;
  }
  const t0 = Date.now();
  const histFilter = { type: "or", filters: monthsOf(from).map(m => ({ columnName: "month", condition: "eq", value: m })) };
  let histOk = true;
  const [clients, history, bonusSent] = await Promise.all([
    readClients(from),
    readRows(TRADE_HISTORY_TABLE, { filter: histFilter, max: 20000 }).catch(() => { histOk = false; return [] as Row[]; }),
    readBonusSent(),
  ]);
  console.log(`[admin-data] read from ${from}: clients=${clients.length} history=${history.length} bonusSent=${bonusSent.first.size} ${Date.now() - t0} ms`);
  return { from, at: Date.now(), clients, history, bonusSent: bonusSent.first, bonusTimes: bonusSent.all, bonusApps: bonusSent.apps, bonusRows: bonusSent.rows, full: histOk && bonusSent.rows.length ? t0 : 0 };
}

/** The rule of readClients for one row. */
export function wanted(r: Row, from: string) {
  const start = dayStartUtc(from), since = (v: unknown) => toMillis(v) >= start;
  return since(r.createdAt) || APPS.some(([c]) => since(r[c])) || since(r[TASK4_COL]) || !!r.bonus_status || !!r.assigned_to;
}
const top = (l: Row[], f: (r: Row) => number) => { let m = 0; for (const r of l) { const v = f(r); if (v > m) m = v; } return m; };
async function readNew(old: Data, from: string): Promise<Data> {
  const t0 = Date.now(), id = (r: Row) => Number(r.id) || 0, upd = (r: Row) => toMillis(r.updatedAt) || 0;
  // A line that was written at the same moment can become visible a little later, so each read goes back a bit.
  const cFloor = top(old.clients, upd) - 15000, hTop = top(old.history, id), bTop = top(old.bonusRows!, id);
  if (cFloor <= 0 || !hTop || !bTop) throw new Error("no marks");
  const months = new Set(monthsOf(from)), max = 5000;
  const [cl, hi, bo] = await Promise.all([
    readRows(n8nConfig().tables.clients, { sortBy: "updatedAt:desc", max, stop: r => upd(r) < cFloor }),
    readRows(TRADE_HISTORY_TABLE, { sortBy: "id:desc", max, pageSize: 100, stop: r => id(r) <= hTop - 50 }),
    readRows(n8nConfig().tables.messages, { sortBy: "id:desc", max, pageSize: 100, filter: bonusFilter(), stop: r => id(r) <= bTop - 50 }),
  ]);
  for (let i = 1; i < cl.length; i++) if (upd(cl[i]) > upd(cl[i - 1])) throw new Error("not sorted by updatedAt");
  if (cl.length >= max || hi.length >= max || bo.length >= max) throw new Error("too much changed");
  const base = data && data.from === from ? data : old; // steps laid over it while the tables were read stay
  const key = (r: Row) => String(r.client_id ?? r.id), have = new Map(base.clients.map(r => [key(r), r]));
  const changed = cl.filter(r => { const o = have.get(key(r)); return o ? JSON.stringify(o) !== JSON.stringify(r) : wanted(r, from); });
  const hIds = new Set(base.history.map(id)), hNew = hi.filter(r => !hIds.has(id(r)) && months.has(String(r.month)));
  const bIds = new Set(base.bonusRows!.map(id)), bNew = bo.filter(r => !bIds.has(id(r)));
  const ms = () => { const x = Date.now() - t0; if (process.env.ADMIN_LOG || x > 3000 || changed.length > 200) console.log(`[admin-data] new: clients=${changed.length} history=${hNew.length} bonus=${bNew.length} ${x} ms`); };
  if (!changed.length && !hNew.length && !bNew.length) { ms(); base.at = Date.now(); return base; } // same object: every number worked out stays valid
  let clients = base.clients;
  if (changed.length) { for (const r of changed) if (wanted(r, from)) have.set(key(r), r); else have.delete(key(r)); clients = [...have.values()]; }
  // A step laid over the data has no id; the real line takes its place.
  const step = (r: Row) => [r.client_id, r.event, r.campaign || "", toMillis(r.at)].join("|"), real = new Set(hNew.map(step));
  const history = hNew.length ? [...base.history.filter(r => id(r) || !real.has(step(r))), ...hNew] : base.history;
  const b = bNew.length ? bonusOf([...base.bonusRows!, ...bNew]) : { first: base.bonusSent, all: base.bonusTimes, apps: base.bonusApps!, rows: base.bonusRows! };
  ms();
  return { from, at: Date.now(), clients, history, bonusSent: b.first, bonusTimes: b.all, bonusApps: b.apps, bonusRows: b.rows, full: base.full };
}

/** Earliest day any range button needs: start of this month or 6 days ago, whichever is earlier. */
const coverFrom = () => { const m = rangeFor("month").from, w = rangeFor("7d").from; return m < w ? m : w; };

function refresh(from: string) {
  // Steps saved while (or just before) the tables were read are laid over it, so a number never jumps back.
  const t0 = Date.now();
  if (!loadingP) loadingP = readAll(from).then(d => { for (const x of recent) if (x.saved > t0 - 30000) lay(d, x); data = d; return d; }).finally(() => { loadingP = null; });
  return loadingP;
}

/** v7.9 (29 Dec 2026): a trade step counts at once, not with the next read of the tables (that took 2 to 4 minutes on the leaderboard). */
const recent: TradeNote[] = [];
function lay(d: Data, x: TradeNote) {
  const h = x.history, same = (r: Row) => String(r.client_id) === h.client_id && r.event === h.event && String(r.campaign || "") === h.campaign && toMillis(r.at) === toMillis(h.at);
  if (!d.history.some(same)) d.history.push({ ...h } as unknown as Row);
  const c = d.clients.find(r => String(r.client_id ?? "") === h.client_id);
  if (c) Object.assign(c, x.row);
}
const tradeListeners: (() => void)[] = [];
export const onTradeLaid = (f: () => void) => { tradeListeners.push(f); };
onTrade(x => {
  recent.push(x); while (recent.length > 500 || (recent.length && recent[0].saved < Date.now() - 15 * 60000)) recent.shift();
  if (data) lay(data, x);
  tradeListeners.forEach(f => f());
});

/** After the admin gives users to members: change the kept copy too, so the dashboard shows it at once. */
const assignedListeners: (() => void)[] = [];
export const onAssigned = (f: () => void) => { assignedListeners.push(f); };
export function patchAssigned(changes: Map<string, string>) {
  assignedListeners.forEach(f => f());
  if (!data) return;
  for (const r of data.clients) { const id = String(r.client_id ?? ""); if (changes.has(id)) r.assigned_to = changes.get(id); }
}

/** Warm the shared data in the background (keep-warm ping). */
export function warmAdmin() { if (!data || Date.now() - data.at > (IS_AISHA ? 90000 : 30000)) return refresh(coverFrom()).then(() => undefined); return Promise.resolve(); }

export async function loadData(r: Range, fresh = false): Promise<{ from: string; clients: Row[]; history: Row[]; bonusSent: Map<string, number>; bonusTimes: Map<string, number[]>; bonusApps?: BonusSend[] }> {
  const need = r.from < coverFrom() ? r.from : coverFrom();
  if (fresh) return refresh(data && data.from < need ? data.from : need);
  if (data && data.from <= need) {
    if (Date.now() - data.at > (IS_AISHA ? 120000 : 30000)) refresh(data.from).catch(() => undefined); // answer now, update in background
    return data;
  }
  const d = await refresh(need);
  // A custom date can start before a load that was already running: read again from the day that is needed.
  return d.from <= need ? d : refresh(need);
}

export const inRange = (t: number, r: Range) => { if (!t) return false; const d = istDay(t); return d >= r.from && d <= r.to; };

export type AccountRow = { t: number; name: string; id: string; phone: string; app: string; taskNo: number; assigned: string };
type FullAccount = { t: number; c: Row; id: string; app: string; taskNo: number };
// v6.0 speed: every account of one data read is worked out once (17,000 clients), then each range only picks its days.
const everyAccount = new WeakMap<Row[], FullAccount[]>();
const ofRow = new WeakMap<Row, FullAccount[]>(); // v8.0: a client that did not change is not worked out again
function allAccounts(clients: Row[]): FullAccount[] {
  const hit = everyAccount.get(clients);
  if (hit) return hit;
  const out: FullAccount[] = [];
  for (const c of clients) {
    const ready = ofRow.get(c); if (ready) { out.push(...ready); continue; }
    const id = String(c.client_id || "");
    if (!/^\d+$/.test(id)) { ofRow.set(c, []); continue; }
    const oldT3 = OLD_TASK3_APP && col3Old(c);
    const done = APPS.map(([col, app]) => ({ t: toMillis(c[col]), app: col === "task_3_completed_at" && task3App(c) ? task3App(c) : oldT3 && col === "task_3_completed_at" ? OLD_TASK3_APP : col2FivePaisa(c) && col === "task_2_completed_at" ? "5paisa" : app })).concat(IS_AISHA ? [] : [{ t: toMillis(c[TASK4_COL]), app: TASK4_APP }]).filter(x => x.t).sort((a, b) => a.t - b.t);
    const mine = done.map((x, i) => ({ t: x.t, c, id, app: x.app, taskNo: i + 1 }));
    ofRow.set(c, mine); out.push(...mine);
  }
  out.sort((a, b) => a.t - b.t);
  everyAccount.set(clients, out);
  return out;
}
export function accounts(clients: Row[], r: Range): AccountRow[] {
  return allAccounts(clients).filter(x => inRange(x.t, r)).map(x => ({ t: x.t, name: String(x.c.first_name || ""), id: x.id, phone: String(x.c.phone_number || "").replace(/\D/g, "").replace(/^91(?=\d{10}$)/, ""), app: x.app, taskNo: x.taskNo, assigned: String(x.c.assigned_to || "") }));
}

export type TradeRow = { t: number; name: string; id: string; event: string; by: string; campaign: string };
export function trades(history: Row[], r: Range): TradeRow[] {
  return history.map(h => ({ t: toMillis(h.at), name: String(h.name || ""), id: String(h.client_id || ""), event: String(h.event || ""), by: String(h.by || ""), campaign: String(h.campaign || "") }))
    .filter(x => inRange(x.t, r)).sort((a, b) => a.t - b.t);
}

export const leads = (clients: Row[], r: Range) => clients.filter(c => /^\d+$/.test(String(c.client_id || "")) && inRange(toMillis(c.createdAt), r)).length;
