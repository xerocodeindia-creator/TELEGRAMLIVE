import { insertRows, findByColumn, n8nConfig, readRows, upsertByClientId } from "@/lib/n8n";
import { IS_AISHA } from "@/lib/brand";
import { listAccounts } from "@/lib/accounts";
import { patchAssigned } from "@/lib/admin-data";
import { raise } from "@/lib/alerts";
import { noteMoved } from "@/lib/assign-patch";
import { GRACE, allowedTill, awaysOf, closeAway, dropAway, endBreak, getLate, lateMin, leaveOf, listBreaks, openAway, switches } from "@/lib/breaks";
import { sharedUsers, type SharedUser } from "@/lib/chat-share";
import { dayKey, dayOff, shift, workDay, works } from "@/lib/duty";
import { isOnline, seenOf } from "@/lib/seen";
import { listMembers, ownerOf } from "@/lib/team";
import { logTransfers } from "@/lib/transfer-log";
import { hasRoom, upi } from "@/lib/pay-help";
import { parseTrades } from "@/lib/trade-apps";

// Ashish Team v6.8 (26 Dec 2026): no user waits for an agent who is not there. v8.7 (1 Jan 2027), the admin's "Auto transfer":
//  - only Activate. Who sent money to a user keeps him (Payment never moves).
//  - an agent on leave (accepted, given, or a day off): his unanswered users go at once.
//  - the switch "chats" on: a user of today who got no answer for 6 minutes goes on, whether his agent is away or online and silent. The new
//    agent has 6 minutes of his own, then it goes on again; with two agents it can come back to the first.
//  - it goes to the agent who is online and has the fewest unanswered users, and from an online agent only to one who has fewer than he has.
//  - an agent gets at most 3 in 10 minutes, or nobody would answer any of them. After 3 moves of one user in a day the admin hears of it.
const MOVES = "MSWKgXOUSImPNMxJ", EVERY = 10000, WAIT = 6 * 60000, SPAN = 10 * 60000, MOST = 3;
const same = (a: string, b: string) => a.trim().toLowerCase() === b.trim().toLowerCase();
const g = globalThis as unknown as { __cover?: ReturnType<typeof setInterval>; __coverRun?: boolean; __coverBoot?: number; __moved?: Map<string, { at: number; n: number; day: string }>; __got?: { name: string; at: number }[]; __wasOff?: Set<string> };

export function startCover() {
  if (IS_AISHA || g.__cover || process.env.NEXT_PHASE === "phase-production-build") return;
  g.__coverBoot = Date.now();
  g.__cover = setInterval(() => { cover().catch(e => console.log("[cover] " + (e instanceof Error ? e.message : e))); }, EVERY);
  (g.__cover as any).unref?.();
}

/** Where an agent on duty is right now. `boot`: a server that was just started has not seen anybody yet, so the time counts from there. */
export function where(o: { online: boolean; last: number; start: number; allowed: number; boot: number; known: boolean; limit: number }, now: number): "here" | "break" | "short" | "away" {
  if (o.allowed > now) return "break";
  if (o.online) return "here";
  if (o.known) return "away";
  return now - Math.max(o.last, o.start, o.allowed, o.boot) >= o.limit ? "away" : "short";
}

export type Helper = { name: string; pending: number; room?: boolean };
/** The one with the fewest unanswered users. Whose UPI payments of today are used up comes last, he could not pay a new user. */
export const pick = (list: Helper[]): Helper | null => [...list].sort((a, b) => Number(b.room !== false) - Number(a.room !== false) || a.pending - b.pending || a.name.localeCompare(b.name))[0] || null;
/** Every unanswered user of today an agent has to answer, also in Payment: this is how busy he is. */
export const busy = (u: SharedUser, dayStart: number) => !!u.bonus && (u.tradeStatus === "" || u.tradeStatus === "payment_sent") && u.unread > 0 && u.lastTime >= dayStart;
/** 1 Jan 2027, the admin: only Activate moves. Who sent money to a user keeps him, also when it was sent for one app only. */
export const waiting = (u: SharedUser, dayStart: number) => !!u.bonus && u.tradeStatus === "" && !Object.values(u.trades || {}).includes("payment_sent") && u.unread > 0 && u.lastTime >= dayStart;

export async function cover(now = Date.now()) {
  if (IS_AISHA || g.__coverRun) return;
  g.__coverRun = true;
  try { await run(now); } finally { g.__coverRun = false; }
}
async function run(now: number) {
  const d = await workDay(now), day = dayKey(now), { start, end } = shift(d, now), names = d.days[day] || [];
  const sw = await switches(now), rule = sw.fine; // fine off = nothing is written down against him; chats off = only leave moves chats
  let known = (await awaysOf(day)).filter(a => a.status === "away");
  if (!rule && known.length) { for (const a of known) await dropAway(a.id); known = []; }
  if (now < start) return;
  const [seen, late] = await Promise.all([seenOf(), getLate()]); let breaks = await listBreaks(now);
  const on = (n: string) => { const s = seen.get(n.trim().toLowerCase()); return !!s && isOnline(s, now); };

  // 1. who came back, who is gone
  for (const a of known) {
    if (!works(d, day, a.name) || allowedTill(breaks, a.name) > now) { await dropAway(a.id); continue; }
    if (!on(a.name) && now < end) continue;
    const c = await closeAway(a.id, Math.min(now, end));
    if (!c) continue;
    const mins = Math.max(1, Math.round((c.to - c.from) / 60000));
    await raise("away:" + c.id, `${c.name} was away ${mins} min`, c.status === "open" ? `Time ${c.no} today, without permission. Fine ₹${c.amount}: open Breaks & fines and press Apply or Forgive.` : c.no <= 2 ? `Time ${c.no} today, without permission. Only a warning.` : `Time ${c.no} today. The fine limit of the day is reached.`, false);
  }
  if (now >= end) return;
  // who comes back from leave: it ends by itself, and the admin hears of it
  const was = (g.__wasOff ||= new Set());
  for (const b of breaks.filter(b => b.status === "accepted" && b.until > now)) {
    if (!on(b.name)) { was.add(b.id); continue; }
    if (!was.delete(b.id)) continue; // not gone yet
    await endBreak(b.name, now); await raise("back:" + b.id, `${b.name} is back`, "Came back from leave.", false); breaks = await listBreaks(now);
  }
  const still = (await awaysOf(day)).filter(a => a.status === "away");
  if (rule) for (const name of names) {
    const last = seen.get(name.toLowerCase())?.last || 0, allowed = allowedTill(breaks, name), min = lateMin(late, name); if (!min) continue;
    if (where({ online: on(name), last, start, allowed, boot: g.__coverBoot || 0, known: still.some(a => same(a.name, name)), limit: min * 60000 + GRACE }, now) === "away") await openAway(name, Math.max(last, start, allowed), now);
  }

  // 2. the unanswered users
  const users = sharedUsers(), today = Date.parse(day + "T00:00:00Z") - 5.5 * 3600000, open = users.filter(u => u.assignedTo && waiting(u, today));
  const [members, accounts] = await Promise.all([listMembers(), listAccounts().catch(() => [])]), free = (n: string) => !!leaveOf(breaks, n, now) || dayOff(d, day, n);
  const isTeam = (n: string) => members.some(m => same(m.name, n)) && (!accounts.length || accounts.some(a => a.active && a.kind !== "caller" && same(a.name, n)));
  const load = new Map<string, number>(); for (const u of users) if (busy(u, today)) { const k = u.assignedTo.trim().toLowerCase(); load.set(k, (load.get(k) || 0) + 1); }
  const pending = (n: string) => load.get(n.trim().toLowerCase()) || 0, add = (n: string, k: number) => load.set(n.trim().toLowerCase(), pending(n) + k);
  for (const m of members) if (isTeam(m.name) && free(m.name)) { // his users in Payment stay his: the admin decides
    const n = users.filter(u => busy(u, today) && u.tradeStatus === "payment_sent" && same(u.assignedTo, m.name)).length;
    if (n) await raise(`pay:${day}:${m.name}`, `${m.name} is on leave`, `${n} ${n === 1 ? "user" : "users"} in Payment ${n === 1 ? "is" : "are"} waiting for a reply. Payment chats are not moved.`, false);
  }
  const moved = (g.__moved ||= new Map()), since = (u: SharedUser) => Math.max(u.waitFrom || u.lastTime, moved.get(u.id)?.at || 0, start, g.__coverBoot || 0);
  const why = (u: SharedUser): "break" | "away" | "slow" | "" => free(u.assignedTo) ? "break" : !sw.chats || now - since(u) < WAIT ? "" : on(u.assignedTo) ? "slow" : "away";
  const todo = open.map(u => ({ u, why: why(u) })).filter(x => x.why).sort((a, b) => Number(b.why === "break") - Number(a.why === "break") || since(a.u) - since(b.u));
  if (!todo.length) return;
  const helpers: Helper[] = [];
  for (const m of members) if (on(m.name) && isTeam(m.name) && !free(m.name)) helpers.push({ name: m.name, room: hasRoom(await upi(m.name, now)), pending: 0 });
  if (!helpers.length) { await raise(`nobody:${day}:${Math.floor(now / 1800000)}`, "No agent is online", `${todo.length} ${todo.length === 1 ? "user is" : "users are"} waiting for a reply.`, sw.alarm || sw.fine); return; }

  // 3. one by one, who waits longest first; the table is asked again before each, in case somebody changed it meanwhile
  const got = (g.__got = (g.__got || []).filter(x => now - x.at < SPAN)), { tables } = n8nConfig(), done: { id: string; name: string; from: string; to: string; why: string }[] = [];
  for (const { u, why: w } of todo.slice(0, 150)) {
    const from = u.assignedTo, can = helpers.filter(h => !same(h.name, from) && got.filter(x => same(x.name, h.name)).length < MOST).map(h => ({ ...h, pending: pending(h.name) })).filter(h => w !== "slow" || h.pending < pending(from)), h = pick(can);
    if (!h) continue;
    try {
      const row = await findByColumn(tables.clients, "client_id", u.id);
      if (!row || !same(ownerOf(row), from) || String(row.trade_status || "") || Object.values(parseTrades(row.trade_apps)).includes("payment_sent")) continue;
      await upsertByClientId(tables.clients, u.id, { assigned_to: h.name });
      noteMoved([u.id], h.name); patchAssigned(new Map([[u.id, h.name]])); add(from, -1); add(h.name, 1); got.push({ name: h.name, at: now });
      const m = moved.get(u.id), n = m?.day === day ? m.n + 1 : 1; moved.set(u.id, { at: now, n, day });
      done.push({ id: u.id, name: u.name || u.id, from, to: h.name, why: w });
      // written at once: the record and the pay for the trade depend on it
      await insertRows(MOVES, [{ at: new Date(now).toISOString(), client_id: u.id, from_member: from, to_member: h.name, why: w }]);
      if (n === MOST) await raise(`round:${day}:${u.id}`, `${u.name || "A user"} still has no reply`, `The chat went to ${MOST} agents today and nobody answered. Now with ${h.name}.`, false);
    } catch (e) { console.log(`[cover] ${u.id}: ${e instanceof Error ? e.message : e}`); }
  }
  if (!done.length) return;
  console.log(`[cover] ${done.length} moved ${JSON.stringify(done.map(x => `${x.from}>${x.to}:${x.why}`))}`);
  for (const [w, by] of [["break", "Auto (leave)"], ["away", "Auto (offline)"], ["slow", "Auto (no reply)"]]) await logTransfers(done.filter(x => x.why === w), by).catch(e => console.log("[transfer-log] " + (e instanceof Error ? e.message : e)));
}

// ---------- the record: whose chat went to whom ----------
export type AutoMove = { t: number; id: string; name: string; phone: string; from: string; to: string; why: string };
/** Every automatic transfer of these days, newest first, with the user's name. */
export async function autoMoves(r: { from: string; to: string }): Promise<AutoMove[]> {
  const a = Date.parse(r.from + "T00:00:00+05:30"), b = Date.parse(r.to + "T00:00:00+05:30") + 86400000, users = new Map(sharedUsers().map(u => [u.id, u as SharedUser & { phone?: string }]));
  const rows = (await readRows(MOVES, { max: 20000, filter: { type: "and", filters: [{ columnName: "at", condition: "gte", value: new Date(a).toISOString() }, { columnName: "at", condition: "lt", value: new Date(b).toISOString() }] } }).catch(() => readRows(MOVES, { max: 20000 }))).map(x => ({ t: Date.parse(String(x.at)) || 0, id: String(x.client_id || ""), from: String(x.from_member || ""), to: String(x.to_member || ""), why: String(x.why || "") })).filter(x => x.t >= a && x.t < b);
  const miss = [...new Set(rows.map(x => x.id))].filter(id => !users.has(id)), extra = new Map<string, { name: string; phone: string }>();
  for (let i = 0; i < miss.length; i += 40) for (const c of await readRows(n8nConfig().tables.clients, { max: 100, filter: { type: "or", filters: miss.slice(i, i + 40).map(id => ({ columnName: "client_id", condition: "eq", value: id })) } }).catch(() => [])) extra.set(String(c.client_id), { name: String(c.first_name || ""), phone: String(c.phone_number || "") });
  return rows.map(x => { const u = users.get(x.id) || extra.get(x.id); return { ...x, name: u?.name || x.id, phone: u?.phone || "" }; }).sort((x, y) => y.t - x.t);
}
