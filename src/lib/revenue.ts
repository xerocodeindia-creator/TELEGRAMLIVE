import { readRows, upsertByClientId, type Row } from "@/lib/n8n";
import { toMillis } from "@/lib/mappers";
import { IS_AISHA } from "@/lib/brand";
import { istDay, type Range } from "@/lib/admin-data";

// Revenue tab (19 Dec 2026, Aarohi only): expected profit from the accounts the bot approved.
// Per app: of the accounts opened, report% reach the partner report; of those, trade% trade.
// Expected = traded × ₹ per trade account + (reported − traded) × ₹ per non-trade account.
// Rates and per-day corrections live in the n8n table aarohi_revenue_settings (client_id = "rates" or "day:YYYY-MM-DD").
export const REVENUE_TABLE = process.env.N8N_REVENUE_TABLE_ID || "IgtiCjriWFvu4FWc";
export const REVENUE_ON = !IS_AISHA;

export type AppRate = { app: string; report: number; trade: number; tradeRs: number; nonTradeRs: number };
export type DayFix = Record<string, { opened?: number; reported?: number; traded?: number }>;

// Ashish's numbers (22 Dec 2026, replaces 19 Dec). Percent values: report% of opened, trade% of reported.
export const DEFAULT_RATES: AppRate[] = [
  { app: "Angel One", report: 25, trade: 50, tradeRs: 400, nonTradeRs: 300 },
  { app: "Choice FinX", report: 80, trade: 50, tradeRs: 300, nonTradeRs: 0 },
  { app: "Upstox", report: 50, trade: 0, tradeRs: 0, nonTradeRs: 300 },
  { app: "Stocko", report: 25, trade: 0, tradeRs: 0, nonTradeRs: 200 },
  { app: "HDFC SKY", report: 50, trade: 0, tradeRs: 0, nonTradeRs: 120 },
  { app: "5paisa", report: 0, trade: 0, tradeRs: 0, nonTradeRs: 0 },
  { app: "Bajaj", report: 0, trade: 0, tradeRs: 0, nonTradeRs: 0 },
];

/** Which app a user's Task 3 slot was: Upstox / Stocko / HDFC SKY from completed_tasks, else by task order. */
function app3(c: Row) {
  const done = String(c.completed_tasks || "");
  if (done.includes("task_3_upstox")) return "Upstox";
  if (done.includes("task_3_stocko")) return "Stocko";
  if (done.includes("task_3_hdfc")) return "HDFC SKY";
  return ["v3", "v4", "v5"].includes(String(c.task_order || "")) ? "HDFC SKY" : "Bajaj";
}
function app2(c: Row) {
  return String(c.completed_tasks || "").includes("task_2_5paisa") || String(c.task_order || "") === "v4" ? "5paisa" : "Choice FinX";
}

/** Accounts opened per IST day and app (each user once per app, on the day the task was approved). */
export function countByDay(clients: Row[], r: Range): Record<string, Record<string, number>> {
  const out: Record<string, Record<string, number>> = {};
  for (const c of clients) {
    if (!/^\d+$/.test(String(c.client_id || ""))) continue;
    const slots: [string, string][] = [["task_1_completed_at", "Angel One"], ["task_2_completed_at", app2(c)], ["task_3_completed_at", app3(c)]];
    for (const [col, app] of slots) {
      const t = toMillis(c[col]);
      if (!t) continue;
      const d = istDay(t);
      if (d < r.from || d > r.to) continue;
      (out[d] ||= {})[app] = (out[d][app] || 0) + 1;
    }
  }
  return out;
}

const num = (v: unknown, max = 1e7) => { const n = Number(v); return Number.isFinite(n) && n >= 0 ? Math.min(n, max) : 0; };

export function cleanRates(list: unknown): AppRate[] {
  const given = Array.isArray(list) ? list : [];
  const byApp = new Map<string, AppRate>();
  for (const x of given as any[]) {
    const app = String(x?.app || "").trim().slice(0, 30);
    if (!app) continue;
    byApp.set(app, { app, report: num(x.report, 100), trade: num(x.trade, 100), tradeRs: num(x.tradeRs, 100000), nonTradeRs: num(x.nonTradeRs, 100000) });
  }
  for (const d of DEFAULT_RATES) if (!byApp.has(d.app)) byApp.set(d.app, d);
  return [...byApp.values()];
}

export function cleanFix(v: unknown): DayFix {
  const out: DayFix = {};
  if (!v || typeof v !== "object") return out;
  for (const [app, f] of Object.entries(v as Record<string, any>)) {
    const k = String(app).trim().slice(0, 30);
    if (!k || !f || typeof f !== "object") continue;
    const e: DayFix[string] = {};
    for (const key of ["opened", "reported", "traded"] as const) {
      if (f[key] !== undefined && f[key] !== null && f[key] !== "") e[key] = Math.round(num(f[key], 100000));
    }
    if (Object.keys(e).length) out[k] = e;
  }
  return out;
}

export async function loadSettings(r: Range): Promise<{ rates: AppRate[]; fixes: Record<string, DayFix> }> {
  const rows = await readRows(REVENUE_TABLE, { max: 5000 });
  let rates = DEFAULT_RATES;
  const fixes: Record<string, DayFix> = {};
  for (const row of rows) {
    const id = String(row.client_id || "");
    let val: unknown = null;
    try { val = JSON.parse(String(row.value || "null")); } catch { continue; }
    if (id === "rates") rates = cleanRates(val);
    else if (id.startsWith("day:")) { const d = id.slice(4); if (d >= r.from && d <= r.to) fixes[d] = cleanFix(val); }
  }
  return { rates: cleanRates(rates), fixes };
}

export async function saveRates(rates: AppRate[], by: string) {
  await upsertByClientId(REVENUE_TABLE, "rates", { value: JSON.stringify(rates), updated_by: by });
}
export async function saveDayFix(day: string, fix: DayFix, by: string) {
  await upsertByClientId(REVENUE_TABLE, "day:" + day, { value: JSON.stringify(fix), updated_by: by });
}
