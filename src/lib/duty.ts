import { findByColumn, upsertByClientId } from "@/lib/n8n";
import { awayRule, breakOf } from "@/lib/breaks";
import { REVENUE_TABLE } from "@/lib/revenue";
import { seenOf } from "@/lib/seen";

// Ashish Team v6.2 (25 Dec 2026): who works on which day. On such a day the agent's phone rings at the start until he is in the app,
// and again when the app is away for more than 5 minutes, until the end. Taking him off the day (day off) stops it.
export type Duty = { from: string; to: string; days: Record<string, string[]> };
const IST = 5.5 * 3600 * 1000, DAY = 86400000;
const g = globalThis as unknown as { __duty?: Duty; __dutyLoad?: Promise<Duty> };
const time = (v: unknown, d: string) => /^([01]\d|2[0-3]):[0-5]\d$/.test(String(v)) ? String(v) : d;
export const dayKey = (t: number) => new Date(t + IST).toISOString().slice(0, 10);

export function cleanDuty(v: any, now = Date.now()): Duty {
  const days: Record<string, string[]> = {}, old = dayKey(now - 14 * DAY);
  if (v?.days && typeof v.days === "object") for (const [d, l] of Object.entries(v.days)) if (/^20\d\d-\d\d-\d\d$/.test(d) && d >= old && Array.isArray(l)) days[d] = [...new Set(l.map(x => String(x).trim().slice(0, 40)).filter(Boolean))].slice(0, 100);
  const from = time(v?.from, "09:30"), to = time(v?.to, "15:30");
  return from < to ? { from, to, days } : { from: "09:30", to: "15:30", days };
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
/** What one agent's phone needs: today and tomorrow. */
export async function dutyFor(name: string, now = Date.now()) {
  const [d, br, rule] = await Promise.all([getDuty(), breakOf(name, now), awayRule(now)]), a = dayKey(now), b = dayKey(now + DAY);
  let brk = br ? { status: br.status as string, mins: br.mins, asked: br.asked, until: br.until } : null;
  // Rule off: once he was in the app today his phone does not ring again. The phone counts an "ended" break as being there until its time,
  // so it gets one until the end of the work (no app update needed). Asking for a break and its answer show as before.
  if (!rule && works(d, a, name)) {
    const t = shift(d, now), last = (await seenOf()).get(name.trim().toLowerCase())?.last || 0;
    if (last >= t.start && now < t.end) {
      if (!brk || brk.status === "ended" || brk.status === "cancelled" || (brk.status === "accepted" && brk.until <= now)) brk = { status: "ended", mins: brk?.mins || 0, asked: brk?.asked || 0, until: t.end };
      else if (brk.status === "accepted") brk = { ...brk, until: t.end };
    }
  }
  return { from: d.from, to: d.to, ...(brk ? { break: brk } : {}), days: { [a]: works(d, a, name), [b]: works(d, b, name) } };
}
/** Start and end of the work time of that moment's day. */
export function shift(d: { from: string; to: string }, now: number) {
  const base = Date.parse(dayKey(now) + "T00:00:00Z") - IST, at = (s: string) => base + (+s.slice(0, 2) * 60 + +s.slice(3)) * 60000;
  return { start: at(d.from), end: at(d.to) };
}
