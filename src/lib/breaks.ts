import { findByColumn, upsertByClientId } from "@/lib/n8n";
import { REVENUE_TABLE } from "@/lib/revenue";

// Ashish Team v6.8 (26 Dec 2026): an agent asks to go offline for a while, the admin accepts or rejects. Until then he counts as on duty.
// Also here: being away without asking (one record per time, a fine only when the admin presses Apply) and the amounts for all of it.
const IST = 5.5 * 3600 * 1000, MIN = 60000;
const dayOf = (t: number) => new Date(t + IST).toISOString().slice(0, 10);
export const GRACE = 2 * MIN; // so long after his alarm it is written down (warning, fine)

export type Break = { id: string; name: string; asked: number; mins: number; status: "pending" | "accepted" | "rejected" | "ended" | "cancelled"; at: number; until: number; note?: string; given?: boolean };
/** status: away = still gone · warning = first time that day · open = the admin has to decide · applied / forgiven */
export type Away = { id: string; name: string; day: string; from: number; to: number; no: number; amount: number; status: "away" | "warning" | "open" | "applied" | "forgiven" };
export type Rules = { trade: number; payer: number; fine2: number; fine3: number; fineMax: number };
export const RULES: Rules = { trade: 25, payer: 7, fine2: 100, fine3: 150, fineMax: 500 };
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
/** Until when he is allowed to be away: 0 = no break today; a time that has gone = his minutes run from then. */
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
/** v8.7: the admin sends an agent offline himself, or changes the time. `until` = when he has to be back. */
export async function giveBreak(name: string, until: number, note: string, by: string, now = Date.now()): Promise<Break> {
  const s = await state(), live = (x: Break) => same(x.name, name) && (x.status === "pending" || (x.status === "accepted" && x.until > now)), old = s.breaks.find(x => live(x) && x.status === "accepted");
  const b: Break = { id: old?.id || now.toString(36) + Math.random().toString(36).slice(2, 5), name, asked: old?.asked || now, mins: Math.max(1, Math.round((until - (old?.at || now)) / MIN)), status: "accepted", at: old?.at || now, until, given: true, ...(note ? { note: note.slice(0, 120) } : {}) };
  await saveBreaks(s, [...s.breaks.filter(x => x.id !== b.id).map(x => live(x) ? { ...x, status: "cancelled" as const } : x), b], by);
  return b;
}
export const leaveOf = (list: Break[], name: string, now: number) => list.find(b => same(b.name, name) && b.status === "accepted" && b.until > now);

// v8.7: after how many minutes away an agent's phone rings. One number for everybody, and an own one for whoever has it; 0 = his never rings.
export type Late = { all: number; each: Record<string, number> };
const l8 = globalThis as unknown as { __late?: Late };
export function cleanLate(v: any): Late {
  const n = (x: unknown, d: number, low: number) => { const k = Math.round(Number(x)); return Number.isFinite(k) && k >= low && k <= 480 ? k : d; }, each: Record<string, number> = {};
  if (v?.each && typeof v.each === "object") for (const [k, x] of Object.entries(v.each)) { const m = n(x, -1, 0); if (m >= 0) each[k.trim().toLowerCase()] = m; }
  return { all: n(v?.all, 30, 1), each };
}
export async function getLate(): Promise<Late> {
  if (l8.__late) return l8.__late;
  const r = await findByColumn(REVENUE_TABLE, "client_id", "alarm_minutes"); let v = null; try { v = r ? JSON.parse(String(r.value)) : null; } catch {}
  return (l8.__late = cleanLate(v));
}
export const lateMin = (l: Late, name: string) => l.each[name.trim().toLowerCase()] ?? l.all;
/** name "" = everybody (own numbers stay); mins null = the same as everybody again. */
export async function saveLate(name: string, mins: number | null, by: string) {
  const old = await getLate(), k = name.trim().toLowerCase(), each = { ...old.each };
  if (k) { if (mins === null) delete each[k]; else each[k] = mins; }
  const next = cleanLate({ all: k ? old.all : mins, each }); await put("alarm_minutes", next, by); return (l8.__late = next);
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
// 31 Dec 2026 (v8.2), the admin: the switches are in his app now, three of them, each on its own: the alarm, warning + fine, the chats.
// The row holds {"alarm":0,"fine":0,"chats":0}: 0 = on, -1 = off until he turns it on, a time = off until then ("only today" = midnight).
// The old words on / chats / off are still read.
export type Switches = { alarm: boolean; fine: boolean; chats: boolean };
export const SWITCHES = ["alarm", "fine", "chats"] as const;
type Offs = Record<(typeof SWITCHES)[number], number>;
export function readOffs(value: unknown): Offs {
  const v = String(value ?? "").trim();
  if (v.startsWith("{")) try { const o = JSON.parse(v), n = (x: unknown) => { const k = Number(x); return Number.isFinite(k) ? k : 0; }; return { alarm: n(o.alarm), fine: n(o.fine), chats: n(o.chats) }; } catch { /* broken: everything off */ }
  const w = v.toLowerCase();
  return w === "on" ? { alarm: 0, fine: 0, chats: 0 } : { alarm: -1, fine: -1, chats: w === "chats" ? 0 : -1 };
}
const isOn = (off: number, now: number) => off === 0 || (off > 0 && off <= now);
const r = globalThis as unknown as { __awayRule?: { at: number; offs: Offs } };
async function offs(now: number): Promise<Offs> {
  if (r.__awayRule && Math.abs(now - r.__awayRule.at) < MIN) return r.__awayRule.offs;
  const o = await findByColumn(REVENUE_TABLE, "client_id", "away_rule").then(x => readOffs(x?.value)).catch(() => r.__awayRule?.offs ?? readOffs("off"));
  r.__awayRule = { at: now, offs: o };
  return o;
}
export async function switches(now = Date.now()): Promise<Switches> { const o = await offs(now); return { alarm: isOn(o.alarm, now), fine: isOn(o.fine, now), chats: isOn(o.chats, now) }; }
/** For the admin's screen: until = 0 while it is on or off without an end. */
export async function switchList(now = Date.now()) { const o = await offs(now); return Object.fromEntries(SWITCHES.map(k => [k, { on: isOn(o[k], now), until: o[k] > now ? o[k] : 0 }])); }
export async function saveSwitch(key: (typeof SWITCHES)[number], on: boolean, today: boolean, by: string, now = Date.now()) {
  const old = readOffs((await findByColumn(REVENUE_TABLE, "client_id", "away_rule"))?.value);
  const next = { ...old, [key]: on ? 0 : today ? Date.parse(dayOf(now + 24 * 60 * MIN) + "T00:00:00Z") - IST : -1 };
  await put("away_rule", next, by);
  r.__awayRule = { at: now, offs: next };
}

export async function awaysOf(day: string) { return (await state()).aways.filter(a => a.day === day); }
export async function recentAways(n = 60) { return (await state()).aways.slice(-n).reverse(); }
export async function openAway(name: string, from: number, now = Date.now()) {
  const s = await state(), day = dayOf(now);
  if (s.aways.some(a => a.day === day && a.status === "away" && same(a.name, name))) return;
  await saveAways(s, [...s.aways, { id: now.toString(36) + Math.random().toString(36).slice(2, 5), name, day, from, to: 0, no: 0, amount: 0, status: "away" }], "server");
}
/** A day off or an accepted break came meanwhile: it does not count. */
export async function dropAway(id: string) { const s = await state(); await saveAways(s, s.aways.filter(a => a.id !== id), "server"); }
/** v8.7: the first two times that day a warning, the 3rd time fine2, from the 4th on fine3, never more than the day's limit. Forgiven ones do not count. */
export function fineFor(before: Away[], r: Rules): { no: number; amount: number; status: Away["status"] } {
  const l = before.filter(a => a.status !== "forgiven" && a.status !== "away"), no = l.length + 1, had = l.reduce((n, a) => n + a.amount, 0);
  if (no <= 2) return { no, amount: 0, status: "warning" };
  const amount = Math.max(0, Math.min(no === 3 ? r.fine2 : r.fine3, r.fineMax - had));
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
