import { istDay, loadData, rangeFor, trades, type TradeRow } from "@/lib/admin-data";
import { IS_AISHA } from "@/lib/brand";
import { recentRows, sharedUsers, type SharedUser } from "@/lib/chat-share";
import { getDuty, shift } from "@/lib/duty";
import { earningsOf } from "@/lib/earn";
import { mapMessage, toMillis } from "@/lib/mappers";
import { isOnline, seenOf } from "@/lib/seen";
import { listMembers } from "@/lib/team";
import { walletOf } from "@/lib/wallet";

// Ashish Team v7.3 (27 Dec 2026): what changes by the minute on a member card. Always of today, whatever dates are chosen, and not part of
// the kept numbers of a date range. A part that is not known is left out. A problem here never stops the page.
export type LiveOne = { online: boolean; made: number; waiting?: number; reply?: number; wallet?: number; low?: boolean; last?: number; line?: number[]; hour?: number; hot?: boolean; eta?: number; doneAt?: number; only?: number };
export type Live = Record<string, LiveOne>;
const STEPS = 24, HOUR = 3600000, IST = 5.5 * HOUR;
const same = (a: string, b: string) => a.trim().toLowerCase() === b.trim().toLowerCase();

/** Trades of today of one agent, each user and app once, oldest first. */
export function doneTimes(list: TradeRow[], name: string): number[] {
  const m = new Map<string, number>();
  for (const x of list) if (x.event === "done" && same(x.by, name)) { const k = x.id + "|" + x.campaign; if (!m.has(k)) m.set(k, x.t); }
  return [...m.values()].sort((a, b) => a - b);
}
/** The small graph: trades added up from the start of the work day (or his first trade) till now. */
export function lineOf(t: number[], start: number, now: number): number[] {
  const a = Math.min(start, now - HOUR, ...(t.length ? [t[0] - 600000] : []));
  return Array.from({ length: STEPS + 1 }, (_, i) => t.filter(x => x <= a + (now - a) * i / STEPS).length);
}
/** When the target is reached at his speed of today: doneAt = it is, eta = then, only = what he will have when the work day ends. */
export function goalOf(t: number[], people: number, target: number, start: number, end: number, now: number): Pick<LiveOne, "eta" | "doneAt" | "only"> {
  if (target <= 0) return {};
  if (people >= target) return { doneAt: t[Math.min(t.length, target) - 1] };
  if (!people || t.length < 2) return {};
  const speed = people / Math.max(HOUR / 2, now - Math.min(start, t[0])), at = now + (target - people) / speed;
  if (now >= end) return {};
  return at <= end ? { eta: at } : { only: Math.max(people, Math.floor(people + speed * (end - now))) };
}
/** Middle answer time of today in ms: from a user's first unanswered message to the next message the team wrote itself. */
export function replyTime(chats: { direction: string; time: string }[][], since: number): number | undefined {
  const w: number[] = [];
  for (const c of chats) {
    let from = 0;
    for (const m of c) {
      const t = toMillis(m.time);
      if (m.direction === "in") { if (!from) from = t; }
      else { if (m.direction === "admin" && from >= since) w.push(t - from); from = 0; }
    }
  }
  return w.length ? w.sort((a, b) => a - b)[Math.floor((w.length - 1) / 2)] : undefined;
}
/** Users of his who wrote and still have no answer. */
export const waitingOf = (users: SharedUser[], name: string) => users.filter(u => u.bonus && u.unread > 0 && (u.tradeStatus === "" || u.tradeStatus === "payment_sent") && same(u.assignedTo || "", name)).length;

export async function memberLive(now = Date.now()): Promise<Live | undefined> {
  if (IS_AISHA) return undefined;
  try {
    const [members, seen, data, duty] = await Promise.all([listMembers(), seenOf(), loadData(rangeFor("7d")), getDuty()]);
    const today = trades(data.history, rangeFor("today")), users = sharedUsers(), day = Date.parse(istDay(now) + "T00:00:00Z") - IST, { start, end } = shift(duty, now), out: Live = {};
    for (const m of members) {
      const k = m.name.replace(/\s+/g, " ").trim().toLowerCase(), s = seen.get(m.name.toLowerCase());
      const [e, w] = await Promise.all([earningsOf(m.name, 0).catch(() => null), walletOf(m.name).catch(() => null)]);
      const t = doneTimes(today, m.name), people = new Set(today.filter(x => x.event === "done" && same(x.by, m.name)).map(x => x.id)).size;
      out[k] = {
        online: !!s && isOnline(s, now), made: e ? e.today.made - e.today.cut : 0,
        line: lineOf(t, start, now), hour: t.filter(x => x > now - HOUR).length, ...(t.length ? { last: t[t.length - 1] } : {}),
        ...goalOf(t, people, m.target, start, end, now),
        ...(w?.active ? { wallet: w.balance, low: w.balance < 50 } : {}),
      };
      if (users.length) {
        const mine = users.filter(u => same(u.assignedTo || "", m.name)), r = replyTime(mine.map(u => recentRows(u.id).map(mapMessage).sort((a, b) => a.id - b.id)), day);
        out[k].waiting = waitingOf(users, m.name); if (r !== undefined) out[k].reply = r;
      }
    }
    // Hot: the one with the most trades of the last hour, from three on.
    const best = Object.values(out).sort((a, b) => (b.hour || 0) - (a.hour || 0))[0];
    if (best && (best.hour || 0) >= 3) best.hot = true;
    return out;
  } catch (e) { console.log("[member-live] " + (e instanceof Error ? e.message : e)); return undefined; }
}
