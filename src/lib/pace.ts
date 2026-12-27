import { accounts, istDay, loadData, rangeFor, type Range } from "@/lib/admin-data";
import { toMillis } from "@/lib/mappers";
import type { Row } from "@/lib/n8n";

// Ashish Team v6.0 (25 Dec 2026): how today runs against the last days at the same time, and how many accounts to expect by midnight.
const IST = 5.5 * 3600 * 1000, DAY = 86400000;
const dayStart = (d: string) => Date.parse(d + "T00:00:00Z") - IST;
export type Point = { day: string; accounts: number; leads: number; people: number; full: number; byApp: Record<string, number> };

/** One day up to a time of that day (ms after midnight IST). */
export function pointAt(clients: Row[], day: string, into: number): Point {
  const r: Range = { from: day, to: day, label: day }, a0 = dayStart(day), end = a0 + Math.min(DAY, into);
  const acc = accounts(clients, r), till = acc.filter(x => x.t < end), byApp: Record<string, number> = {};
  for (const x of till) byApp[x.app] = (byApp[x.app] || 0) + 1;
  let leads = 0;
  const mine = new Set<string>();
  for (const c of clients) { if (!/^\d+$/.test(String(c.client_id || ""))) continue; const t = toMillis(c.createdAt); if (t >= a0 && t < end) { leads++; mine.add(String(c.client_id)); } }
  const people = new Set(till.filter(x => mine.has(x.id)).map(x => x.id)).size;
  return { day, accounts: till.length, leads, people, full: acc.length, byApp };
}

/** Midnight forecast: what the last days still opened after this time (newer days count more), as a share and as a number,
 *  then moved by how fast the last hour was against the same hour of those days. */
export function expected(today: number, lastHour: number, past: { at: number; full: number; hour: number }[], left: number): number {
  const p = past.filter(x => x.full >= 20);
  if (!p.length) return today;
  let w = 0, rest = 0, hour = 0;
  p.forEach((x, i) => {
    const k = 1 / (i + 1), add = x.full - x.at;
    const share = x.at >= 15 && today >= 15 ? today * (add / x.at) : add;
    w += k; rest += k * (Math.min(share, add * 2.2) + add) / 2; hour += k * x.hour;
  });
  rest /= w; hour /= w;
  const speed = hour >= 5 && today >= 15 ? Math.sqrt(Math.max(0.5, Math.min(2, lastHour / hour))) : 1;
  const n = today + rest * (left < 1 ? 1 + (speed - 1) : speed);
  return Math.max(today, n >= 100 ? Math.round(n / 10) * 10 : Math.round(n));
}

let kept: { at: number; clients: Row[]; v: ReturnType<typeof work> } | null = null;
/** Kept for 15 s per data read: the app, the alerts and Revenue ask for the same numbers. */
export async function pace(now = Date.now()) {
  const { clients, from } = await loadData(rangeFor("7d"));
  if (!kept || kept.clients !== clients || now - kept.at > 15000) kept = { at: now, clients, v: work(clients, from, now) };
  return kept.v;
}
function work(clients: Row[], from: string, now: number) {
  const today = istDay(now), into = now - dayStart(today);
  const t = pointAt(clients, today, into), past: Point[] = [];
  const hourOf = (day: string) => { const a = dayStart(day); return accounts(clients, { from: day, to: day, label: day }).filter(x => x.t >= a + into - 3600000 && x.t < a + into).length; };
  const hours: number[] = [];
  for (let i = 1; i <= 6; i++) { const d = istDay(now - i * DAY); if (d < from) break; past.push(pointAt(clients, d, into)); hours.push(hourOf(d)); }
  const lastHour = hourOf(today);
  const exp = expected(t.accounts, lastHour, past.map((x, i) => ({ at: x.accounts, full: x.full, hour: hours[i] })), (DAY - into) / 3600000);
  return { at: now, today: t, yesterday: past[0] || null, before: past[1] || null, expected: exp, hour: lastHour };
}
