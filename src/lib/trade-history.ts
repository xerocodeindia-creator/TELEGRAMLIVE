import { insertRows, readRows } from "@/lib/n8n";
import { IS_AISHA } from "@/lib/brand";

// Aisha team app: one row per trade step (payment_sent / done / not_interested / back_to_tq), kept for reporting.
// Rows of a finished month are deleted only after the admin says "Haan" on Telegram (n8n monthly ask).
// aisha_trade_history / aarohi_trade_history
export const TRADE_HISTORY_TABLE = IS_AISHA ? "4ocBRPmHG2W93Lmr" : "xxKDoB65wPW6JiEM";
const IST = 5.5 * 3600 * 1000;

/** v7.9 (29 Dec 2026): the admin's numbers learn a step the moment it is saved. `row` = the new columns of the client. */
export type TradeNote = { saved: number; history: Record<string, string>; row: Record<string, string> };
const g = globalThis as unknown as { __tradeMark?: { boot: string; n: number; wait: Set<() => void>; tell: ((x: TradeNote) => void)[] } };
const M = () => (g.__tradeMark ||= { boot: Date.now().toString(36), n: 0, wait: new Set(), tell: [] });
export const onTrade = (f: (x: TradeNote) => void) => { M().tell.push(f); };
export const tradeMark = () => `${M().boot}.${M().n}`;
/** Resolves at the next trade step, or after `ms`. */
export function nextTrade(ms: number, signal?: AbortSignal): Promise<void> {
  return new Promise(ok => {
    const m = M(), end = () => { clearTimeout(t); m.wait.delete(end); signal?.removeEventListener("abort", end); ok(); }, t = setTimeout(end, Math.max(0, ms));
    m.wait.add(end); signal?.addEventListener("abort", end);
  });
}

export async function logTradeEvent(clientId: string, name: string, event: string, campaign: string, by: string, atIso: string, row: Record<string, string> = {}) {
  const month = new Date(Date.parse(atIso) + IST).toISOString().slice(0, 7);
  try {
    const history = { client_id: clientId, name, event, campaign, by, at: atIso, month };
    await insertRows(TRADE_HISTORY_TABLE, [history]);
    const m = M(); m.n++;
    for (const f of m.tell) try { f({ saved: Date.now(), history, row }); } catch { /* only the numbers wait for the next read */ }
    for (const f of [...m.wait]) f();
    return true;
  } catch (error) {
    console.log(`[trade-history] insert failed ${clientId} ${event}: ${error instanceof Error ? error.message : String(error)}`);
    return false;
  }
}

/** The apps whose trade was marked Done for this user before. */
export async function appsDone(clientId: string): Promise<Set<string>> {
  const rows = await readRows(TRADE_HISTORY_TABLE, { filter: { type: "and", filters: [{ columnName: "client_id", condition: "eq", value: clientId }, { columnName: "event", condition: "eq", value: "done" }] }, max: 100 });
  return new Set(rows.map(r => String(r.campaign || "")));
}
