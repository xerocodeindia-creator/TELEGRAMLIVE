import { findByColumn, upsertByClientId } from "@/lib/n8n";
import { IS_AISHA } from "@/lib/brand";

// ASHISH TEAM v8.5 (31 Dec 2026): the month the agents are paid for does not have to end with the calendar. December 2026 runs till 5 January
// 2027 (the work began late); January starts on the 6th. Earnings, advance, funds and wallet all use these months. The admin can move the end.
const TABLE = "IgtiCjriWFvu4FWc", ROW = "pay_months", IST = 5.5 * 3600 * 1000, DAY = 86400000;
const FIRST: Record<string, string> = { "2026-12": "2027-01-05" };
const g = globalThis as unknown as { __payEnds?: Record<string, string>; __payEndsLoad?: Promise<void> };
const at = (d: string) => Date.parse(d + "T12:00:00Z"), iso = (t: number) => new Date(t).toISOString().slice(0, 10);
const step = (m: string, n: number) => { const [y, k] = m.split("-").map(Number); return new Date(Date.UTC(y, k - 1 + n, 1)).toISOString().slice(0, 7); };
const lastOf = (m: string) => iso(at(step(m, 1) + "-01") - DAY);
const okMonth = (m: string) => /^20\d\d-(0[1-9]|1[0-2])$/.test(m);

export async function loadPayMonths() {
  if (IS_AISHA || g.__payEnds) return;
  await (g.__payEndsLoad ||= findByColumn(TABLE, "client_id", ROW).then(r => { let v: any = {}; try { v = r ? JSON.parse(String(r.value)) : {}; } catch {} g.__payEnds = { ...FIRST, ...(v && typeof v === "object" ? v : {}) }; }).catch(() => undefined).finally(() => { g.__payEndsLoad = undefined; }));
}
const end = (m: string) => (g.__payEnds || FIRST)[m] || lastOf(m);
export type PayMonth = { month: string; from: string; to: string };
export const payMonth = (m: string): PayMonth => ({ month: m, from: iso(at(end(step(m, -1))) + DAY), to: end(m) });
/** The pay month of a day; back 1 = the one before it. */
export function payMonthOf(day: string, back = 0): PayMonth {
  let m = step(day.slice(0, 7), -1);
  while (end(m) < day) m = step(m, 1);
  return payMonth(step(m, -back));
}
export const payNow = (back = 0, now = Date.now()) => payMonthOf(new Date(now + IST).toISOString().slice(0, 10), back);
/** For the date buttons of the app. */
export const payButtons = () => ({ cur: payNow(), prev: payNow(1) });
export const monthName = (m: string) => new Date(at(m + "-01")).toLocaleDateString("en-IN", { month: "long", year: "numeric", timeZone: "UTC" });
export { okMonth };

/** The admin moves the last day of a month: from the 20th of it to the 20th of the next one. */
export async function savePayEnd(m: string, day: string, by: string): Promise<string> {
  if (!okMonth(m) || !/^\d{4}-\d{2}-\d{2}$/.test(day) || day < m + "-20" || day > step(m, 1) + "-20") return "Choose a day from the 20th of this month to the 20th of the next";
  await loadPayMonths(); if (!g.__payEnds) return "Could not load, try again";
  const v = { ...g.__payEnds, [m]: day };
  await upsertByClientId(TABLE, ROW, { value: JSON.stringify(v), updated_by: by });
  g.__payEnds = v; return "";
}
void loadPayMonths();
