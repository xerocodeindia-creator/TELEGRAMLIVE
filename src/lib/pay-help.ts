import { findByColumn, upsertByClientId } from "@/lib/n8n";
import { REVENUE_TABLE } from "@/lib/revenue";
import { moves, walletOf } from "@/lib/wallet";

// Ashish Team v6.8 (26 Dec 2026): a bank account can send about 20 UPI payments a day. An agent whose limit is used asks a teammate to pay:
// the chat stays his, the teammate sees it only for this payment and pays from his own wallet.
const IST = 5.5 * 3600 * 1000, KEEP = 60 * 60000;
export const PER_BANK = 20;
export type Help = { id: string; chatId: string; user: string; app: string; appName: string; rs: number; from: string; to: string; t: number; at: number; status: "open" | "paid" | "refused" | "cancelled" };
type State = { list: Help[]; banks: Record<string, number> };
const g = globalThis as unknown as { __payHelp?: State; __payHelpLoad?: Promise<State> };
const same = (a: string, b: string) => a.trim().toLowerCase() === b.trim().toLowerCase();

async function state(): Promise<State> {
  if (g.__payHelp) return g.__payHelp;
  const read = async (id: string) => { const r = await findByColumn(REVENUE_TABLE, "client_id", id); try { return r ? JSON.parse(String(r.value)) : null; } catch { return null; } };
  return (g.__payHelpLoad ||= Promise.all([read("pay_help"), read("banks")]).then(([l, b]) => (g.__payHelp = { list: Array.isArray(l) ? l : [], banks: b && typeof b === "object" ? b : {} })).finally(() => { g.__payHelpLoad = undefined; }));
}
async function save(s: State, next: Help[], by: string) { next = next.slice(-100); await upsertByClientId(REVENUE_TABLE, "pay_help", { value: JSON.stringify(next), updated_by: by }); s.list = next; }

export async function setBanks(name: string, n: number) {
  const s = await state(), next = { ...s.banks, [name.toLowerCase()]: Math.max(0, Math.min(10, Math.round(n) || 0)) };
  await upsertByClientId(REVENUE_TABLE, "banks", { value: JSON.stringify(next), updated_by: name }); s.banks = next;
}
/** Payments sent today and how many his bank accounts allow (limit 0 = he has not said how many he has). */
export async function upi(name: string, now = Date.now()) {
  const s = await state(), day = new Date(now + IST).toISOString().slice(0, 10), banks = s.banks[name.toLowerCase()] || 0;
  const sent = (await moves(name, 1000)).filter(m => m.kind === "pay" && new Date(m.t + IST).toISOString().slice(0, 10) === day).length;
  return { sent, limit: banks * PER_BANK, banks };
}
export const hasRoom = (u: { sent: number; limit: number }) => !u.limit || u.sent < u.limit;

const open = (h: Help, now: number) => h.status === "open" && now - h.t < KEEP;
/** What his screen shows: payments asked from him, and his own open or just refused ones. */
export async function helpFor(name: string, now = Date.now()) {
  const l = (await state()).list;
  return { todo: l.filter(h => open(h, now) && same(h.to, name)), mine: l.filter(h => same(h.from, name) && (open(h, now) || (h.status === "refused" && now - h.at < 10 * 60000))) };
}
export async function openHelp(chatId: string, to: string, now = Date.now()) { return (await state()).list.find(h => h.chatId === chatId && same(h.to, to) && open(h, now)); }

export async function askHelp(h: Omit<Help, "id" | "t" | "at" | "status">, now = Date.now()) {
  const s = await state(), n: Help = { ...h, id: now.toString(36) + Math.random().toString(36).slice(2, 5), t: now, at: 0, status: "open" };
  await save(s, [...s.list.map(x => x.chatId === h.chatId && x.app === h.app && x.status === "open" ? { ...x, status: "cancelled" as const, at: now } : x), n], h.from);
  return n;
}
/** The one who was asked refuses, the one who asked cancels. */
export async function closeHelp(id: string, name: string, now = Date.now()) {
  const s = await state(), h = s.list.find(x => x.id === id);
  if (!h || h.status !== "open" || (!same(h.to, name) && !same(h.from, name))) return null;
  const n: Help = { ...h, status: same(h.to, name) ? "refused" : "cancelled", at: now };
  await save(s, s.list.map(x => x.id === id ? n : x), name);
  return n;
}
/** Paid by anybody: every open request for this user and app is over. */
export async function helpPaid(chatId: string, app: string, by: string, now = Date.now()) {
  const s = await state();
  if (s.list.some(h => h.chatId === chatId && h.app === app && h.status === "open")) await save(s, s.list.map(h => h.chatId === chatId && h.app === app && h.status === "open" ? { ...h, status: same(h.to, by) ? "paid" as const : "cancelled" as const, at: now } : h), by);
}
/** v8.1: money in the wallet does not decide any more (it may go below zero), only the UPI payments left. */
export async function canPay(name: string) { const [w, u] = await Promise.all([walletOf(name), upi(name)]); return { ok: hasRoom(u), wallet: w.active, balance: w.balance, ...u }; }
