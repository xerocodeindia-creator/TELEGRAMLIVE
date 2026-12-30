import { findByColumn, upsertByClientId } from "@/lib/n8n";
import { REVENUE_TABLE } from "@/lib/revenue";

// Ashish Team v6.8 (26 Dec 2026): an agent asks to go offline for a while, the admin accepts or rejects. Until then he counts as on duty.
// Also here: being away without asking (one record per time, a fine only when the admin presses Apply) and the amounts for all of it.
const IST = 5.5 * 3600 * 1000, MIN = 60000;
const dayOf = (t: number) => new Date(t + IST).toISOString().slice(0, 10);
export const LATE = 5 * MIN;  // the alarm rings
export const COVER = 7 * MIN; // two minutes later his replies go to somebody else

export type Break = { id: string; name: string; asked: number; mins: number; status: "pending" | "accepted" | "rejected" | "ended" | "cancelled"; at: number; until: number };
/** status: away = still gone · warning = first time that day · open = the admin has to decide · applied / forgiven */
export type Away = { id: string; name: string; day: string; from: number; to: number; no: number; amount: number; status: "away" | "warning" | "open" | "applied" | "forgiven" };
export type Rules = { trade: number; payer: number; fine2: number; fine3: number; fineMax: number };
export const RULES: Rules = { trade: 25, payer: 7, fine2: 25, fine3: 50, fineMax: 100 };
type State = { breaks: Break[]; aways: Away[]; rules: Rules };
const g = globalThis as unknown as { __breaks?: State; __breaksLoad?: Promise<State> };
const same = (a: string, b: string) => a.trim().toLowerCase() === b.trim().toLowerCase();

export function cleanRules(v: any): Rules {
  const n = (x: unknown, d: number) => { const k = Math.round(Number(x)); return x !== "" && x !== null && x !== undefined && Number.isFinite(k) && k >= 0 && k <= 5000 ? k : d; };
  const r = { trade: n(v?.trade, RULES.trade), payer: n(v?.payer, RULES.payer), fine2: n(v?.fine2, RULES.fine2), fine3: n(v?.fine3, RULES.fine3), fineMax: n(v?.fineMax, RULES.fineMax) };
  return { ...r, payer: Math.min(r.payer, r.trade) };
}
async function state(): Promise<State> {
  if (g.__breaks) return g.__breaks;
  const read = async (id: string) => { const r = await findByColumn(REVENUE_TABLE, "client_id", id); try { return r ? JSON.parse(String(r.value)) : null; } catch { return null; } };
  return (g.__breaksLoad ||= Promise.all([read("breaks"), read("aways"), read("earn_rules")]).then(([b, a, r]) => (g.__breaks = { breaks: Array.isArray(b) ? b : [], aways: Array.isArray(a) ? a : [], rules: cleanRules(r) })).finally(() => { g.__breaksLoad = undefined; }));
}
const put = (id: string, v: unknown, by: string) => upsertByClientId(REVENUE_TABLE, id, { value: JSON.stringify(v), updated_by: by });
/** Saved first; memory follows only when the table has it. */
async function saveBreaks(s: State, next: Break[], by: string) { next = next.slice(-80); await put("breaks", next, by); s.breaks = next; }
async function saveAways(s: State, next: Away[], by: string) { next = next.slice(-200); await put("aways", next, by); s.aways = next; }

export const getRules = async () => (await state()).rules;
export async function saveRules(v: unknown, by: string) { const s = await state(), r = cleanRules(v); await put("earn_rules", r, by); return (s.rules = r); }

// ---------- break asked for ----------

const alive = (b: Break, now: number) => dayOf(b.asked) === dayOf(now) && (b.status !== "pending" || now - b.asked < 60 * MIN);
export async function listBreaks(now = Date.now()) { return (await state()).breaks.filter(b => alive(b, now)); }
/** His last one today: what his phone and his screen show. */
export async function breakOf(name: string, now = Date.now()): Promise<Break | null> { const l = (await listBreaks(now)).filter(b => same(b.name, name)); return l[l.length - 1] || null; }
/** Until when he is allowed to be away: 0 = no break today; a time that has gone = his 5 minutes run from then. */
export function allowedTill(list: Break[], name: string) { return Math.max(0, ...list.filter(b => same(b.name, name) && (b.status === "accepted" || b.status === "ended")).map(b => b.until)); }

export async function askBreak(name: string, mins: number, now = Date.now()): Promise<Break> {
  const s = await state(), b: Break = { id: now.toString(36) + Math.random().toString(36).slice(2, 5), name, asked: now, mins: Math.max(5, Math.min(480, Math.round(mins))), status: "pending", at: 0, until: 0 };
  await saveBreaks(s, [...s.breaks.map(x => same(x.name, name) && x.status === "pending" ? { ...x, status: "cancelled" as const } : x), b], name);
  return b;
}
export async function answerBreak(id: string, yes: boolean, by: string, now = Date.now()): Promise<Break | null> {
  const s = await state(), b = s.breaks.find(x => x.id === id);
  if (!b || b.status !== "pending" || !alive(b, now)) return null;
  const n: Break = { ...b, status: yes ? "accepted" : "rejected", at: now, until: yes ? now + b.mins * MIN : 0 };
  await saveBreaks(s, s.breaks.map(x => x.id === id ? n : x), by);
  return n;
}
/** Back early, or he does not need it any more. */
export async function endBreak(name: string, now = Date.now()) {
  const s = await state(), live = (x: Break) => same(x.name, name) && (x.status === "pending" || (x.status === "accepted" && x.until > now));
  if (s.breaks.some(live)) await saveBreaks(s, s.breaks.map(x => !live(x) ? x : x.status === "pending" ? { ...x, status: "cancelled" as const } : { ...x, status: "ended" as const, until: now }), name);
}

// ---------- away without asking ----------

// 28 Dec 2026, the admin: "ye off kar do" — no alarm after 5 minutes, no chats moved after 7, no warning and no fine for being away without
// asking. The start-of-day alarm and the accepted breaks stay. A settings row client_id = away_rule, value = on brings it back (within a minute).
// 30 Dec 2026, the admin: "on kar do ye" for the chats only. value = chats: after 7 minutes his waiting chats of today go to an agent who is
// online, and still no alarm, no warning, no fine.
type AwayMode = "on" | "chats" | "off";
const r = globalThis as unknown as { __awayRule?: { at: number; mode: AwayMode } };
export async function awayMode(now = Date.now()): Promise<AwayMode> {
  if (r.__awayRule && Math.abs(now - r.__awayRule.at) < MIN) return r.__awayRule.mode;
  const mode = await findByColumn(REVENUE_TABLE, "client_id", "away_rule").then((x): AwayMode => { const v = String(x?.value || "").trim().toLowerCase(); return v === "on" || v === "chats" ? v : "off"; }).catch(() => r.__awayRule?.mode ?? "off");
  r.__awayRule = { at: now, mode };
  return mode;
}
/** The full rule: alarm, warning and fine. */
export const awayRule = async (now = Date.now()) => (await awayMode(now)) === "on";

export async function awaysOf(day: string) { return (await state()).aways.filter(a => a.day === day); }
export async function recentAways(n = 60) { return (await state()).aways.slice(-n).reverse(); }
export async function openAway(name: string, from: number, now = Date.now()) {
  const s = await state(), day = dayOf(now);
  if (s.aways.some(a => a.day === day && a.status === "away" && same(a.name, name))) return;
  await saveAways(s, [...s.aways, { id: now.toString(36) + Math.random().toString(36).slice(2, 5), name, day, from, to: 0, no: 0, amount: 0, status: "away" }], "server");
}
/** A day off or an accepted break came meanwhile: it does not count. */
export async function dropAway(id: string) { const s = await state(); await saveAways(s, s.aways.filter(a => a.id !== id), "server"); }
/** First time that day a warning, then the fine, never more than the day's limit. Forgiven ones do not count. */
export function fineFor(before: Away[], r: Rules): { no: number; amount: number; status: Away["status"] } {
  const l = before.filter(a => a.status !== "forgiven" && a.status !== "away"), no = l.length + 1, had = l.reduce((n, a) => n + a.amount, 0);
  if (no === 1) return { no, amount: 0, status: "warning" };
  const amount = Math.max(0, Math.min(no === 2 ? r.fine2 : r.fine3, r.fineMax - had));
  return { no, amount, status: amount ? "open" : "warning" };
}
export async function closeAway(id: string, to: number): Promise<Away | null> {
  const s = await state(), a = s.aways.find(x => x.id === id);
  if (!a || a.status !== "away") return null;
  const n: Away = { ...a, to, ...fineFor(s.aways.filter(x => x.day === a.day && x.id !== id && same(x.name, a.name)), s.rules) };
  await saveAways(s, s.aways.map(x => x.id === id ? n : x), "server");
  return n;
}
export async function decideAway(id: string, apply: boolean, by: string): Promise<Away | null> {
  const s = await state(), a = s.aways.find(x => x.id === id);
  if (!a || a.status !== "open") return null;
  const n: Away = { ...a, status: apply ? "applied" : "forgiven" };
  await saveAways(s, s.aways.map(x => x.id === id ? n : x), by);
  return n;
}
