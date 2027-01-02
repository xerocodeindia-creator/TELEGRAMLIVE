import { IS_AISHA } from "@/lib/brand";
import { rejectedAt, earnReject } from "@/lib/earn";
import { findByColumn, n8nConfig, readRows, upsertByClientId } from "@/lib/n8n";
import { listMembers } from "@/lib/team";
import { accountsIn, overall, parseTrades, tradesJson, withAccounts } from "@/lib/trade-apps";
import { appsDone, logTradeEvent } from "@/lib/trade-history";

// 2 Jan 2027, the admin: trades marked Done without a proof come to his Telegram with Approve / Reject. n8n sends them and writes his decision
// into this table; the server only carries out what stands there. Reject: the money of that trade goes back, that app is open again, and the
// chat is in Activate of the agent who had marked it Done. Approve changes nothing.
const TABLE = "u9CjH6lhFbOUcFpP", ADMIN = "Admin";
const g = globalThis as unknown as { __review?: Promise<unknown> };
const line = <T,>(f: () => Promise<T>): Promise<T> => { const p = (g.__review || Promise.resolve()).catch(() => undefined).then(f); g.__review = p.catch(() => undefined); return p; };

async function reject(x: { chatId: string; app: string; agent: string }): Promise<string> {
  const t = n8nConfig().tables.clients, row = await findByColumn(t, "client_id", x.chatId); if (!row) return "Client not found";
  const m = withAccounts(parseTrades(row.trade_apps), accountsIn(row.completed_tasks).length ? row.completed_tasks : "[]", await appsDone(x.chatId)); m[x.app] = "pending";
  const o = overall(m, x.app), who = (await listMembers()).find(a => a.name.toLowerCase() === x.agent.trim().toLowerCase())?.name || String(row.assigned_to || "");
  const now = { trade_apps: tradesJson(m), trade_status: o.status, trade_status_at: o.status ? String(row.trade_status_at || "") : "", trade_status_by: o.status ? String(row.trade_status_by || "") : "", trade_campaign: o.status ? o.campaign : "", assigned_to: who };
  await upsertByClientId(t, x.chatId, now);
  await logTradeEvent(x.chatId, String(row.first_name || ""), "back_to_tq", x.app, ADMIN, new Date().toISOString(), now);
  const cut = await earnReject(x.chatId, x.app, ADMIN);
  return `${cut.length ? cut.map(c => `₹${c.amount} cut from ${c.member}`).join(", ") : "No money was paid for it"}. Chat is with ${who || "nobody"}.`;
}
/** Everything he rejected that is not carried out yet. Safe to call at any time: without his decision in the table nothing happens. */
export const applyReviews = (id = "") => line(async () => {
  if (IS_AISHA) return "";
  const rows = (await readRows(TABLE, { max: 2000, filter: { type: "and", filters: [{ columnName: "decision", condition: "eq", value: "reject" }] } })).filter(r => !r.applied || String(r.client_id) === id);
  let out = "";
  for (const r of rows) {
    const key = String(r.client_id); if (r.applied) { out = String(r.result || ""); continue; }
    const x = { chatId: String(r.chat_id || ""), app: String(r.app || ""), agent: String(r.agent || "") };
    if (!/^\d{1,24}$/.test(x.chatId) || !["angel", "choice"].includes(x.app)) continue;
    const res = await rejectedAt(x.chatId, x.app) > Date.parse(String(r.sent_at || "")) ? "Already rejected" : await reject(x);
    await upsertByClientId(TABLE, key, { applied: "1", result: res });
    console.log(`[review] ${key} rejected: ${res}`); if (key === id) out = res;
  }
  return out;
});
