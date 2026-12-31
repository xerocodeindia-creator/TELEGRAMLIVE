// Ashish Team (2 Dec 2026, Aarohi only): one user can need trades in more than one app.
// client_progress.trade_apps keeps a small JSON map  app -> "pending" | "payment_sent" | "done",
// e.g. {"choice":"done","angel":"pending"}. trade_status stays the user's overall status (tabs, lock, reports):
// it becomes "done" only when no app is still pending / payment sent. Team Dhruv (Aisha) too since v2.4 (6 Dec 2026,
// aisha_client_progress.trade_apps).
export const TRADE_APPS_ON = true;
import { IS_AISHA } from "@/lib/brand";
// v6.2 (25 Dec 2026, Aarohi): 5paisa and Stocko too.
export const TRADE_APPS: readonly string[] = IS_AISHA ? ["choice", "angel", "hdfc", "others"] : ["choice", "angel", "5paisa", "stocko", "hdfc", "others"];
export const PAY_APPS = ["choice", "angel", "hdfc"];
export const APP_NAME: Record<string, string> = { choice: "Choice", angel: "Angel", "5paisa": "5paisa", stocko: "Stocko", hdfc: "HDFC", others: "Others" };
const STATES = new Set(["pending", "payment_sent", "done"]);
export type TradeMap = Record<string, string>;

export function normApp(v: unknown): string {
  const s = String(v ?? "").trim().toLowerCase();
  return (TRADE_APPS as readonly string[]).includes(s) ? s : "";
}

export function parseTrades(v: unknown): TradeMap {
  const out: TradeMap = {};
  try {
    const o = JSON.parse(String(v || "{}"));
    if (o && typeof o === "object" && !Array.isArray(o)) for (const k of TRADE_APPS) if (STATES.has(String(o[k]))) out[k] = String(o[k]);
  } catch {}
  return out;
}

export const tradesJson = (m: TradeMap) => JSON.stringify(m);

/** Apps still open (pending first is not important: payment_sent wins). */
export function overall(m: TradeMap, lastApp: string): { status: string; campaign: string } {
  const open = Object.keys(m).filter(k => m[k] !== "done");
  if (!open.length) return { status: "done", campaign: lastApp };
  const paid = open.find(k => m[k] === "payment_sent");
  return paid ? { status: "payment_sent", campaign: paid } : { status: "", campaign: open[0] };
}

/** Bonus / custom message sent for an app: mark it pending unless it is already paid or done. */
export function withPending(m: TradeMap, app: string): TradeMap {
  if (!app || m[app] === "done" || m[app] === "payment_sent") return m;
  return { ...m, [app]: "pending" };
}

/** v8.3 (31 Dec 2026, Aarohi): the apps in which the user has opened an account, from the tasks he finished in the bot. */
export function accountsIn(completed: unknown): string[] {
  try { const l = JSON.parse(String(completed || "[]")); return Array.isArray(l) ? ["choice", "angel"].filter(a => l.some(t => String(t).toLowerCase().includes(a))) : []; } catch { return []; }
}
/** Has he an account in Choice / Angel that is not in the map yet? That app gets its place: done when its trade was done before, else pending.
 *  So Done for one app no longer closes a user whose other trade is still open. */
export function withAccounts(m: TradeMap, completed: unknown, doneBefore: Set<string>): TradeMap {
  const out = { ...m };
  for (const a of accountsIn(completed)) if (!out[a]) out[a] = doneBefore.has(a) ? "done" : "pending";
  return out;
}
