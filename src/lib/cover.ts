import { insertRows, findByColumn, n8nConfig, upsertByClientId } from "@/lib/n8n";
import { IS_AISHA } from "@/lib/brand";
import { listAccounts } from "@/lib/accounts";
import { patchAssigned } from "@/lib/admin-data";
import { raise } from "@/lib/alerts";
import { isTraining } from "@/lib/training-name";
import { noteMoved } from "@/lib/assign-patch";
import { COVER, allowedTill, awayMode, awaysOf, closeAway, dropAway, listBreaks, openAway } from "@/lib/breaks";
import { sharedUsers, type SharedUser } from "@/lib/chat-share";
import { dayKey, getDuty, shift, works } from "@/lib/duty";
import { isOnline, seenOf } from "@/lib/seen";
import { listMembers, ownerOf } from "@/lib/team";
import { logTransfers } from "@/lib/transfer-log";
import { hasRoom, upi } from "@/lib/pay-help";
import { payRates, walletOf } from "@/lib/wallet";

// Ashish Team v6.8 (26 Dec 2026): no user waits for an agent who is not there. While an agent is on an accepted break, or gone for 7 minutes
// without asking, every reply of his users that nobody answered goes to an agent who is online. Only chats with an unanswered reply of today
// move; the others stay his. A moved chat stays with the new agent.
const MOVES = "MSWKgXOUSImPNMxJ", EVERY = 10000;
const same = (a: string, b: string) => a.trim().toLowerCase() === b.trim().toLowerCase();
const g = globalThis as unknown as { __cover?: ReturnType<typeof setInterval>; __coverRun?: boolean; __coverBoot?: number };

export function startCover() {
  if (IS_AISHA || g.__cover || process.env.NEXT_PHASE === "phase-production-build") return;
  g.__coverBoot = Date.now();
  g.__cover = setInterval(() => { cover().catch(e => console.log("[cover] " + (e instanceof Error ? e.message : e))); }, EVERY);
  (g.__cover as any).unref?.();
}

/** Where an agent on duty is right now. `boot`: a server that was just started has not seen anybody yet, so the time counts from there. */
export function where(o: { online: boolean; last: number; start: number; allowed: number; boot: number; known: boolean }, now: number): "here" | "break" | "short" | "away" {
  if (o.allowed > now) return "break";
  if (o.online) return "here";
  if (o.known) return "away";
  return now - Math.max(o.last, o.start, o.allowed, o.boot) >= COVER ? "away" : "short";
}

export type Helper = { name: string; pending: number; balance: number; wallet: boolean; room?: boolean };
/** The one with the fewest waiting users. A chat that still needs a payment prefers agents whose wallet has the money for it. */
export function pick(list: Helper[], need: number): Helper | null {
  const rich = need > 0 ? list.filter(h => h.room !== false && (!h.wallet || h.balance >= need)) : list;
  const from = rich.length ? rich : list;
  return [...from].sort((a, b) => a.pending - b.pending || b.balance - a.balance || a.name.localeCompare(b.name))[0] || null;
}
/** What a payment for this user costs; 0 = already paid, so the wallet does not matter. */
export function needOf(u: SharedUser, rates: Record<string, number>) {
  if (u.tradeStatus === "payment_sent") return 0;
  const l = Object.entries(u.trades || {}).filter(([, s]) => s === "pending").map(([a]) => rates[a] || 0).filter(Boolean);
  return l.length ? Math.max(...l) : Math.min(...Object.values(rates).concat(5000)) % 5000;
}
export const waiting = (u: SharedUser, dayStart: number) => !!u.bonus && (u.tradeStatus === "" || u.tradeStatus === "payment_sent") && u.unread > 0 && u.lastTime >= dayStart;

export async function cover(now = Date.now()) {
  if (IS_AISHA || g.__coverRun) return;
  g.__coverRun = true;
  try { await run(now); } finally { g.__coverRun = false; }
}
async function run(now: number) {
  const d = await getDuty(), day = dayKey(now); let { start, end } = shift(d, now), names = d.days[day] || [];
  const mode = await awayMode(now), rule = mode === "on"; // off = only accepted breaks move chats; chats = being gone moves them too, but nothing is written down against him
  // No duty list is kept for the day: with "chats" every agent counts, 10:00 - 15:30 (the hours in which trades are done).
  if (mode === "chats" && !names.length) {
    ({ start, end } = shift({ from: "10:00", to: "15:30" }, now));
    if (now >= start && now < end) names = (await listAccounts()).filter(a => a.active && !isTraining(a.name)).map(a => a.name);
  }
  let known = (await awaysOf(day)).filter(a => a.status === "away");
  if (!rule && known.length) { for (const a of known) await dropAway(a.id); known = []; }
  if (now < start || (!names.length && !known.length)) return;
  const [seen, breaks] = await Promise.all([seenOf(), listBreaks(now)]);
  const on = (n: string) => { const s = seen.get(n.trim().toLowerCase()); return !!s && isOnline(s, now); };

  // 1. who came back, who is gone
  for (const a of known) {
    if (!works(d, day, a.name) || allowedTill(breaks, a.name) > now) { await dropAway(a.id); continue; }
    if (!on(a.name) && now < end) continue;
    const c = await closeAway(a.id, Math.min(now, end));
    if (!c) continue;
    const mins = Math.max(1, Math.round((c.to - c.from) / 60000));
    await raise("away:" + c.id, `${c.name} was away ${mins} min`, c.status === "open" ? `Time ${c.no} today, without permission. Fine ₹${c.amount}: open Breaks & fines and press Apply or Forgive.` : c.no === 1 ? "First time today, without permission. Only a warning." : `Time ${c.no} today. The fine limit of the day is reached.`, false);
  }
  if (now >= end) return;
  const still = (await awaysOf(day)).filter(a => a.status === "away"), gone: { name: string; why: "break" | "away" }[] = [];
  for (const name of names) {
    const last = seen.get(name.toLowerCase())?.last || 0, allowed = allowedTill(breaks, name);
    const w = where({ online: on(name), last, start, allowed, boot: g.__coverBoot || 0, known: still.some(a => same(a.name, name)) }, now);
    if (w === "away" && mode === "off") continue;
    if (w === "away" && rule) await openAway(name, Math.max(last, start, allowed), now);
    if (w === "away" || w === "break") gone.push({ name, why: w });
  }
  if (!gone.length) return;

  // 2. their unanswered replies
  const users = sharedUsers(), today = Date.parse(day + "T00:00:00Z") - 5.5 * 3600000;
  const open = users.filter(u => waiting(u, today)), todo = open.filter(u => u.assignedTo && gone.some(x => same(x.name, u.assignedTo)));
  if (!todo.length) return;
  const [members, accounts, rates] = await Promise.all([listMembers(), listAccounts().catch(() => []), payRates()]);
  const helpers: Helper[] = [];
  for (const m of members) {
    if (!on(m.name) || gone.some(x => same(x.name, m.name)) || (accounts.length && !accounts.some(a => a.active && same(a.name, m.name)))) continue;
    const w = await walletOf(m.name);
    helpers.push({ name: m.name, room: hasRoom(await upi(m.name, now)), wallet: w.active, balance: w.balance, pending: open.filter(u => same(u.assignedTo, m.name)).length });
  }
  if (!helpers.length) { await raise(`nobody:${day}:${Math.floor(now / 900000)}`, "No agent is online", `${todo.length} ${todo.length === 1 ? "user is" : "users are"} waiting for a reply.`, mode !== "chats"); return; }

  // 3. one by one, oldest first; the table is asked again before each, in case somebody changed it meanwhile
  const { tables } = n8nConfig(), done: { id: string; name: string; from: string; to: string; why: string }[] = [];
  for (const u of todo.sort((a, b) => a.lastTime - b.lastTime).slice(0, 150)) {
    const h = pick(helpers, needOf(u, rates)), from = gone.find(x => same(x.name, u.assignedTo))!;
    if (!h) break;
    if (on(from.name) && from.why === "away") continue; // he came back this second
    try {
      const row = await findByColumn(tables.clients, "client_id", u.id);
      if (!row || !same(ownerOf(row), from.name) || !["", "payment_sent"].includes(String(row.trade_status || ""))) continue;
      await upsertByClientId(tables.clients, u.id, { assigned_to: h.name });
      noteMoved([u.id], h.name); patchAssigned(new Map([[u.id, h.name]])); h.pending++;
      done.push({ id: u.id, name: u.name || u.id, from: from.name, to: h.name, why: from.why });
      // written at once: the pay for the trade depends on it
      await insertRows(MOVES, [{ at: new Date(Date.now()).toISOString(), client_id: u.id, from_member: from.name, to_member: h.name, why: from.why }]);
    } catch (e) { console.log(`[cover] ${u.id}: ${e instanceof Error ? e.message : e}`); }
  }
  if (!done.length) return;
  console.log(`[cover] ${done.length} moved ${JSON.stringify(done.map(x => `${x.from}>${x.to}:${x.why}`))}`);
  for (const why of ["break", "away"]) await logTransfers(done.filter(x => x.why === why), why === "break" ? "Auto (break)" : "Auto (offline)").catch(e => console.log("[transfer-log] " + (e instanceof Error ? e.message : e)));
}
