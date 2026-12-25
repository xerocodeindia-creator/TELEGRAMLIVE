import { istDay } from "@/lib/admin-data";
import { IS_AISHA } from "@/lib/brand";
import { findByColumn, readRows, sendTelegram, upsertByClientId } from "@/lib/n8n";
import { pace } from "@/lib/pace";
import { REVENUE_TABLE, loadGoal } from "@/lib/revenue";

// Ashish Team v6.0 (25 Dec 2026), admin only: goal reached, an account link full, and his own timed alerts ("6 PM: accounts").
// Checked by the keep-warm ping every few minutes and whenever the app asks. The phone shows them as notifications;
// they go to his Telegram too only when he switches that on in the app.
const QUEUE = "CUql2dsXNLB1nXeb", ADMIN_CHAT = "905651310", IST = 5.5 * 3600 * 1000, DAY = 86400000;
export type Timed = { id: string; time: string; text: string; count: boolean; daily: boolean; on: boolean; day: string };
export type Fired = { id: string; t: number; title: string; text: string };
export type AlertSet = { telegram: boolean; goal: boolean; links: boolean; timed: Timed[] };
const FRESH: AlertSet = { telegram: false, goal: true, links: true, timed: [] };
type Kept = { set: AlertSet; log: Fired[]; at: number };
const g = globalThis as unknown as { __alerts?: Kept; __alertsRun?: Promise<void> };

const read = async (id: string) => { const r = await findByColumn(REVENUE_TABLE, "client_id", id); try { return r ? JSON.parse(String(r.value)) : null; } catch { return null; } };
export async function loadAlerts(): Promise<Kept> {
  if (g.__alerts && Date.now() - g.__alerts.at < 10 * 60000) return g.__alerts;
  const [set, log] = await Promise.all([read("alerts"), read("alerts_log")]);
  return (g.__alerts = { set: cleanSet(set), log: Array.isArray(log) ? log : [], at: Date.now() });
}

export function cleanSet(v: any): AlertSet {
  if (!v || typeof v !== "object") return { ...FRESH, timed: [] };
  const timed = (Array.isArray(v.timed) ? v.timed : []).slice(0, 20).filter((x: any) => /^([01]\d|2[0-3]):[0-5]\d$/.test(String(x?.time))).map((x: any) => ({
    id: String(x.id || "").replace(/[^a-z0-9]/gi, "").slice(0, 20) || Math.random().toString(36).slice(2, 10), time: String(x.time), text: String(x.text || "").trim().slice(0, 200),
    count: x.count !== false, daily: x.daily !== false, on: x.on !== false, day: /^20\d\d-\d\d-\d\d$/.test(String(x.day)) ? String(x.day) : istDay(Date.now()) }));
  return { telegram: v.telegram === true, goal: v.goal !== false, links: v.links !== false, timed };
}
export async function saveAlerts(set: AlertSet, by: string) {
  const k = await loadAlerts();
  await upsertByClientId(REVENUE_TABLE, "alerts", { value: JSON.stringify(set), updated_by: by });
  k.set = set;
}

/** A timed alert is due from its minute on, for one hour (so a restart does not lose it, and an old one never comes late). */
export function due(x: Timed, now: number) {
  const day = istDay(now), min = Math.floor(((now + IST) % DAY) / 60000), at = +x.time.slice(0, 2) * 60 + +x.time.slice(3);
  return x.on && (x.daily || x.day === day) && min >= at && min < at + 60;
}

export function checkAlerts(): Promise<void> {
  if (IS_AISHA) return Promise.resolve();
  if (!g.__alertsRun) g.__alertsRun = run().finally(() => { g.__alertsRun = undefined; });
  return g.__alertsRun;
}
async function run() {
  const k = await loadAlerts(), now = Date.now(), day = istDay(now), had = new Set(k.log.map(x => x.id)), add: Fired[] = [];
  const put = (id: string, title: string, text: string) => { if (!had.has(id)) add.push({ id, t: now, title, text }); };
  const [p, goal, links] = await Promise.all([pace(), loadGoal(), k.set.links ? readRows(QUEUE, { max: 100, pageSize: 100 }).catch(() => []) : []]);
  if (k.set.goal && p.today.accounts >= goal) put("goal:" + day, "Goal complete 🎯", `${p.today.accounts} accounts ho gaye, goal ${goal} tha.`);
  for (const l of links) { const n = Number(l.done) || 0, target = Number(l.target) || 0; if (target && n >= target) put(`link:${l.code}:${target}`, `${l.name || "Link"} complete`, `${n} of ${target} accounts ho gaye.`); }
  for (const x of k.set.timed) if (due(x, now)) {
    const c = p.today, y = p.yesterday, apps = Object.entries(c.byApp).sort((a, b) => b[1] - a[1]).map(([a, n]) => `${a} ${n}`).join(", ");
    put(`timed:${x.id}:${day}:${x.time}`, x.text || `Accounts: ${c.accounts}`, x.count ? `${c.accounts} accounts (${apps}). Leads ${c.leads}.${y ? ` Yesterday same time ${y.accounts}.` : ""} Expected till 12 AM: ${p.expected}.` : "Aapka reminder.");
  }
  if (!add.length) return;
  k.log = [...add, ...k.log].slice(0, 60);
  await upsertByClientId(REVENUE_TABLE, "alerts_log", { value: JSON.stringify(k.log), updated_by: "server" });
  console.log("[alerts] " + add.map(x => x.id).join(" "));
  if (k.set.telegram) for (const x of add) await sendTelegram(ADMIN_CHAT, `🔔 ${x.title}\n${x.text}`).catch(() => undefined);
}
