import { findByColumn, upsertByClientId } from "@/lib/n8n";
import { listAccounts } from "@/lib/accounts";
import { breakOf, getLate, lateMin, switches } from "@/lib/breaks";
import { REVENUE_TABLE } from "@/lib/revenue";
import { seenOf } from "@/lib/seen";
import { isTraining } from "@/lib/training-name";

// Ashish Team v6.2 (25 Dec 2026): who works on which day. On such a day the agent's phone rings at the start until he is in the app,
// and again when the app is away for more than 5 minutes, until the end. Taking him off the day (day off) stops it.
export type Duty = { from: string; to: string; days: Record<string, string[]>; off?: Record<string, string[]> };
const IST = 5.5 * 3600 * 1000, DAY = 86400000;
const g = globalThis as unknown as { __duty?: Duty; __dutyLoad?: Promise<Duty> };
const time = (v: unknown, d: string) => /^([01]\d|2[0-3]):[0-5]\d$/.test(String(v)) ? String(v) : d;
export const dayKey = (t: number) => new Date(t + IST).toISOString().slice(0, 10);

export function cleanDuty(v: any, now = Date.now()): Duty {
  const days: Record<string, string[]> = {}, old = dayKey(now - 14 * DAY);
  if (v?.days && typeof v.days === "object") for (const [d, l] of Object.entries(v.days)) if (/^20\d\d-\d\d-\d\d$/.test(d) && d >= old && Array.isArray(l)) days[d] = [...new Set(l.map(x => String(x).trim().slice(0, 40)).filter(Boolean))].slice(0, 100);
  const off: Record<string, string[]> = {}; // v8.7: who has a day off, on days without a list
  if (v?.off && typeof v.off === "object") for (const [d, l] of Object.entries(v.off)) if (/^20\d\d-\d\d-\d\d$/.test(d) && d >= old && Array.isArray(l) && l.length) off[d] = [...new Set(l.map(x => String(x).trim().slice(0, 40)).filter(Boolean))].slice(0, 100);
  const from = time(v?.from, "09:30"), to = time(v?.to, "15:30");
  return { ...(from < to ? { from, to } : { from: "09:30", to: "15:30" }), days, ...(Object.keys(off).length ? { off } : {}) };
}
export async function getDuty(): Promise<Duty> {
  if (g.__duty) return g.__duty;
  return (g.__dutyLoad ||= findByColumn(REVENUE_TABLE, "client_id", "duty").then(r => { let v = null; try { v = r ? JSON.parse(String(r.value)) : null; } catch {} return (g.__duty = cleanDuty(v)); }).finally(() => { g.__dutyLoad = undefined; }));
}
export async function saveDuty(v: Duty, by: string) {
  const d = cleanDuty(v);
  await upsertByClientId(REVENUE_TABLE, "duty", { value: JSON.stringify(d), updated_by: by });
  return (g.__duty = d);
}
/** v7.3: his ID was deleted, so no day waits for him any more. */
export async function dropFromDuty(name: string, by: string) {
  const d = await getDuty(), k = name.trim().toLowerCase();
  if (!Object.values(d.days).some(l => l.some(x => x.toLowerCase() === k))) return;
  await saveDuty({ ...d, days: Object.fromEntries(Object.entries(d.days).map(([day, l]) => [day, l.filter(x => x.toLowerCase() !== k)])) }, by);
}
export const works = (d: Duty, day: string, name: string) => (d.days[day] || []).some(x => x.toLowerCase() === name.trim().toLowerCase());
export const dayOff = (d: Duty, day: string, name: string) => (d.off?.[day] || []).some(x => x.toLowerCase() === name.trim().toLowerCase()) || (!!d.days[day]?.length && !works(d, day, name));
/** Nobody keeps a duty list any more. On a day without one everybody who was in the app since the start of the work time works, except those
 *  with a day off. Who did not come at all has a free day: no alarm, no fine. v8.7: the hours are always the admin's duty time (9:30 - 15:30),
 *  and this counts also while the alarm is off, so that an agent can ask to go offline and the admin hears who is away. */
export async function workDay(now = Date.now()): Promise<Duty> {
  const d = await getDuty(), day = dayKey(now);
  if (d.days[day]?.length) return d;
  const came = shift(d, now).start, [seen, accounts] = await Promise.all([seenOf(), listAccounts()]);
  return { ...d, days: { ...d.days, [day]: accounts.filter(a => a.active && a.kind !== "caller" && !isTraining(a.name) && !dayOff(d, day, a.name) && (seen.get(a.name.toLowerCase())?.last || 0) >= came).map(a => a.name) } };
}
/** What one agent's phone needs: today and tomorrow. */
export async function dutyFor(name: string, now = Date.now()) {
  const sw = await switches(now), late = lateMin(await getLate(), name), rule = sw.alarm && late > 0, [d, kept, br] = await Promise.all([workDay(now), getDuty(), breakOf(name, now)]), a = dayKey(now), b = dayKey(now + DAY);
  let brk: { status: string; mins: number; asked: number; until: number; back?: number; note?: string } | null = br ? { status: br.status as string, mins: br.mins, asked: br.asked, until: br.until, ...(br.note ? { note: br.note } : {}) } : null;
  // Alarm off: once he was in the app today his phone does not ring again. The phone counts an "ended" break as being there until its time,
  // so it gets one until the end of the work (no app update needed). Asking for a break and its answer show as before.
  // Without a kept duty list there is no start-of-day alarm either. A break asked for or refused does not count as being there, so the phone
  // also gets the end of the work as its start: it never rings before its start.
  let from = d.from;
  if (!rule && works(d, a, name)) {
    const t = shift(d, now), last = (await seenOf()).get(name.trim().toLowerCase())?.last || 0;
    if ((last >= t.start || !kept.days[a]?.length) && now < t.end) {
      from = d.to;
      if (!brk || brk.status === "ended" || brk.status === "cancelled" || (brk.status === "accepted" && brk.until <= now)) brk = { status: "ended", mins: brk?.mins || 0, asked: brk?.asked || 0, until: t.end };
      else if (brk.status === "accepted") brk = { ...brk, until: Math.max(t.end, brk.until), back: brk.until };
    }
  }
  return { from, to: d.to, late: late || 30, ...(brk ? { break: brk } : {}), days: { [a]: works(d, a, name), [b]: works(d, b, name) } };
}
/** Start and end of the work time of that moment's day. */
export function shift(d: { from: string; to: string }, now: number) {
  const base = Date.parse(dayKey(now) + "T00:00:00Z") - IST, at = (s: string) => base + (+s.slice(0, 2) * 60 + +s.slice(3)) * 60000;
  return { start: at(d.from), end: at(d.to) };
}
