import { findByColumn, insertRows, readRows, upsertByClientId } from "@/lib/n8n";
import { IS_AISHA } from "@/lib/brand";
import { REVENUE_TABLE } from "@/lib/revenue";

// Ashish Team v6.2 (25 Dec 2026): each agent's wallet for the small amounts sent to users before a trade. It is only the account of it:
// the admin writes what he gave, every payment sent from the app takes its amount off. No real money moves here.
// One row per movement in n8n (amount + or -); the balance is their sum. Read once after a start, then kept in memory (one server).
const TABLE = "x5sonr3FeS2PLhLO";
const IST = 5.5 * 3600 * 1000;
const dayOf = (t: number) => new Date(t + IST).toISOString().slice(0, 10);
export type Move = { t: number; member: string; kind: "add" | "fix" | "pay"; amount: number; app: string; chatId: string; user: string; note: string; by: string };
type State = { rows: Move[]; rates: Record<string, number> };
const g = globalThis as unknown as { __wallet?: State; __walletLoad?: Promise<State> };
export const PAY_RATES: Record<string, number> = { angel: 10, choice: 20 }; // the others have no fixed amount until the admin sets one

async function state(): Promise<State> {
  if (g.__wallet) return g.__wallet;
  return (g.__walletLoad ||= Promise.all([readRows(TABLE, { max: 50000, pageSize: 250 }), findByColumn(REVENUE_TABLE, "client_id", "pay_rates")]).then(([rows, r]) => {
    let rates = PAY_RATES;
    try { if (r) rates = cleanPayRates(JSON.parse(String(r.value))); } catch {}
    const list = rows.map(x => ({ t: Date.parse(String(x.at)) || 0, member: String(x.member || ""), kind: String(x.kind) as Move["kind"], amount: Number(x.amount) || 0, app: String(x.app || ""), chatId: String(x.chat_id || ""), user: String(x.user_name || ""), note: String(x.note || ""), by: String(x.by_name || "") }));
    return (g.__wallet = { rows: list.sort((a, b) => a.t - b.t), rates });
  }).finally(() => { g.__walletLoad = undefined; }));
}
export function cleanPayRates(v: any): Record<string, number> {
  const out: Record<string, number> = {};
  if (v && typeof v === "object") for (const [k, n] of Object.entries(v)) { const x = Math.round(Number(n)); if (/^[a-z0-9]{2,20}$/.test(k) && x > 0 && x <= 5000) out[k] = x; }
  return out;
}

const mine = (s: State, member: string) => { const k = member.trim().toLowerCase(); return s.rows.filter(x => x.member.toLowerCase() === k); };
export type Wallet = { active: boolean; balance: number; givenToday: number; spentToday: number; given: number; spent: number; lastAdd: number };
export function sumUp(rows: Move[], now = Date.now()): Wallet {
  const day = dayOf(now), w: Wallet = { active: false, balance: 0, givenToday: 0, spentToday: 0, given: 0, spent: 0, lastAdd: 0 };
  for (const x of rows) {
    w.balance += x.amount;
    if (x.kind === "pay") { w.spent -= x.amount; if (dayOf(x.t) === day) w.spentToday -= x.amount; continue; }
    w.active = true; w.given += x.amount; if (dayOf(x.t) === day) w.givenToday += x.amount;
    if (x.amount > 0) w.lastAdd = Math.max(w.lastAdd, x.t);
  }
  return w;
}
export async function walletOf(member: string): Promise<Wallet> { if (IS_AISHA) return sumUp([]); return sumUp(mine(await state(), member)); }
export async function moves(member: string, n = 200): Promise<Move[]> { return mine(await state(), member).slice(-n).reverse(); }
export async function payRates() { return (await state()).rates; }
export async function savePayRates(v: unknown, by: string) {
  const s = await state(), rates = cleanPayRates(v);
  await upsertByClientId(REVENUE_TABLE, "pay_rates", { value: JSON.stringify(rates), updated_by: by });
  s.rates = rates; return rates;
}

const row = (m: Move) => ({ at: new Date(m.t).toISOString(), member: m.member, kind: m.kind, amount: m.amount, app: m.app, chat_id: m.chatId, user_name: m.user.slice(0, 80), note: m.note.slice(0, 200), by_name: m.by.slice(0, 40) });
/** The admin gives money (+) or corrects the balance (+ or -). Saved first, shown after. */
export async function addMoney(member: string, amount: number, kind: "add" | "fix", note: string, by: string) {
  const s = await state(), m: Move = { t: Date.now(), member, kind, amount, app: "", chatId: "", user: "", note, by };
  await insertRows(TABLE, [row(m)]);
  s.rows.push(m);
  return sumUp(mine(s, member));
}

/** v7.0: the balance becomes exactly this. The difference is written down, so the history stays whole. */
export async function setBalance(member: string, to: number, by: string) {
  const now = sumUp(mine(await state(), member));
  return to === now.balance ? now : addMoney(member, to - now.balance, "fix", `Balance set to ${to}`, by);
}

export type Hold = { ok: true; move: Move | null } | { ok: false; error: string; short?: { rs: number; balance: number; lastAdd: number } };
/** Before a payment goes: the amount is put aside at once, so two payments at the same moment can never spend the same money.
 *  An agent who never got a wallet pays as before (nothing is counted). */
export async function hold(member: string, app: string, appName: string, chatId: string, user: string, asked: unknown): Promise<Hold> {
  const s = await state(), w = sumUp(mine(s, member));
  if (!w.active) return { ok: true, move: null };
  const own = Math.round(Number(asked)), rs = s.rates[app] || (own > 0 && own <= 5000 ? own : 0);
  if (!rs) return { ok: false, error: `${appName} has no fixed amount. Enter the amount in the new app` };
  if (w.balance < rs) return { ok: false, error: `Not enough money in your wallet. Balance ₹${w.balance}, ${appName} needs ₹${rs}. The admin has been informed`, short: { rs, balance: w.balance, lastAdd: w.lastAdd } };
  const move: Move = { t: Date.now(), member, kind: "pay", amount: -rs, app, chatId, user, note: "", by: member };
  s.rows.push(move);
  return { ok: true, move };
}
/** The payment did not go: the amount is free again. */
export async function release(move: Move | null) { if (!move) return; const s = await state(), i = s.rows.indexOf(move); if (i >= 0) s.rows.splice(i, 1); }
/** The payment went: written down (tried again when n8n is slow). */
export async function settle(move: Move | null) {
  if (!move) return;
  for (let i = 0; ; i++) {
    try { await insertRows(TABLE, [row(move)]); return; }
    catch (e) { if (i >= 4) { console.log(`[wallet] NOT SAVED ${JSON.stringify(row(move))}: ${e instanceof Error ? e.message : e}`); return; } await new Promise(r => setTimeout(r, 2000 * (i + 1))); }
  }
}
