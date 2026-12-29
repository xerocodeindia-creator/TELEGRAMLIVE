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
type Data = { from: string; at: number; clients: Row[]; history: Row[]; bonusSent: Map<string, number>; bonusTimes: Map<string, number[]>; bonusApps?: BonusSend[] };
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
async function readBonusSent(): Promise<{ first: Map<string, number>; all: Map<string, number[]>; apps: BonusSend[] }> {
  const out = new Map<string, number>(), all = new Map<string, number[]>(), apps: BonusSend[] = [];
  // Aisha (Team Dhruv): "Bonus Campaign - Log" writes task_id "" and event_key "<chat>_out_bonus_step1_<msg id>" (both modes).
  const filters = IS_AISHA
    ? [{ columnName: "event_key", condition: "like", value: "%_out_bonus_step1_%" }, { columnName: "direction", condition: "eq", value: "outbound" }]
    : [{ columnName: "task_id", condition: "eq", value: "bonus_campaign" }, { columnName: "direction", condition: "eq", value: "outbound" }];
  const rows = await readRows(n8nConfig().tables.messages, { filter: { type: "and", filters }, max: 20000 }).catch(() => [] as Row[]);
  for (const r of rows) {
    if (String(r.send_status || "sent") !== "sent") continue;
    const id = String(r.chat_id || r.user_id || "");
    const t = toMillis(r.event_time) || toMillis(r.createdAt);
    if (id && t && !IS_AISHA) apps.push({ id, t, app: messageApp(String(r.text || r.caption || "")) });
    if (id && t) all.set(id, [...(all.get(id) || []), t]);
    if (id && t && (!out.has(id) || t < out.get(id)!)) out.set(id, t);
  }
  return { first: out, all, apps };
}

async function readAll(from: string): Promise<Data> {
  const t0 = Date.now();
  const months = new Set<string>();
  for (let t = dayStartUtc(from); t <= Date.now(); t += DAY) months.add(istDay(t).slice(0, 7));
  const histFilter = { type: "or", filters: [...months].map(m => ({ columnName: "month", condition: "eq", value: m })) };
  const [clients, history, bonusSent] = await Promise.all([
    readClients(from),
    readRows(TRADE_HISTORY_TABLE, { filter: histFilter, max: 20000 }).catch(() => [] as Row[]),
    readBonusSent(),
  ]);
  console.log(`[admin-data] read from ${from}: clients=${clients.length} history=${history.length} bonusSent=${bonusSent.first.size} ${Date.now() - t0} ms`);
  return { from, at: Date.now(), clients, history, bonusSent: bonusSent.first, bonusTimes: bonusSent.all, bonusApps: bonusSent.apps };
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
export function warmAdmin() { if (!data || Date.now() - data.at > 90000) return refresh(coverFrom()).then(() => undefined); return Promise.resolve(); }

export async function loadData(r: Range, fresh = false): Promise<{ from: string; clients: Row[]; history: Row[]; bonusSent: Map<string, number>; bonusTimes: Map<string, number[]>; bonusApps?: BonusSend[] }> {
  const need = r.from < coverFrom() ? r.from : coverFrom();
  if (fresh) return refresh(data && data.from < need ? data.from : need);
  if (data && data.from <= need) {
    if (Date.now() - data.at > 120000) refresh(data.from).catch(() => undefined); // answer now, update in background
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
function allAccounts(clients: Row[]): FullAccount[] {
  const hit = everyAccount.get(clients);
  if (hit) return hit;
  const out: FullAccount[] = [];
  for (const c of clients) {
    const id = String(c.client_id || "");
    if (!/^\d+$/.test(id)) continue;
    const oldT3 = OLD_TASK3_APP && col3Old(c);
    const done = APPS.map(([col, app]) => ({ t: toMillis(c[col]), app: col === "task_3_completed_at" && task3App(c) ? task3App(c) : oldT3 && col === "task_3_completed_at" ? OLD_TASK3_APP : col2FivePaisa(c) && col === "task_2_completed_at" ? "5paisa" : app })).concat(IS_AISHA ? [] : [{ t: toMillis(c[TASK4_COL]), app: TASK4_APP }]).filter(x => x.t).sort((a, b) => a.t - b.t);
    done.forEach((x, i) => out.push({ t: x.t, c, id, app: x.app, taskNo: i + 1 }));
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
