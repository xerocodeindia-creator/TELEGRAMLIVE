import { n8nConfig, readRows } from "@/lib/n8n";
import { IS_AISHA, TEAM_MEMBERS_TABLE } from "@/lib/brand";

// Ashish Team v6.1 (25 Dec 2026): who of the team has the app open, and when. The app asks the server every few seconds only while it is
// open on the screen, so a request of a member = he is there. Kept in memory, written to the members table about once a minute
// (columns last_seen, online_today). Only today's times are kept.
const IST = 5.5 * 3600 * 1000, ONLINE = 60000, GAP = 3 * 60000, SAVE = 60000;
const dayOf = (t: number) => new Date(t + IST).toISOString().slice(0, 10);
export type Seen = { name: string; last: number; day: string; times: [number, number][]; saved: number; left?: number; phone?: string };
const g = globalThis as unknown as { __seen?: Map<string, Seen>; __seenLoad?: Promise<void>; __seenReady?: boolean };
const all = () => (g.__seen ||= new Map());

/** One more sign of life at time t. Shorter breaks than 3 minutes count as the same visit. */
export function mark(s: Seen, t: number) {
  const day = dayOf(t);
  if (s.day !== day) { s.day = day; s.times = []; }
  const cur = s.times[s.times.length - 1];
  if (cur && t - cur[1] < GAP) cur[1] = Math.max(cur[1], t); else s.times.push([t, t]);
  if (s.times.length > 60) s.times.shift();
  s.last = Math.max(s.last, t);
}

function load(): Promise<void> {
  if (g.__seenReady) return Promise.resolve();
  return (g.__seenLoad ||= readRows(TEAM_MEMBERS_TABLE, { max: 500 }).then(rows => {
    const today = dayOf(Date.now());
    for (const r of rows) {
      const name = String(r.name || "").trim(), last = Date.parse(String(r.last_seen || "")) || 0;
      if (!name || !last) continue;
      let o: { day?: string; times?: [number, number][]; phone?: string } = {};
      try { o = JSON.parse(String(r.online_today || "{}")) || {}; } catch {}
      const old = o.day === today && Array.isArray(o.times) ? o.times : [], now = all().get(name.toLowerCase());
      if (!now) { all().set(name.toLowerCase(), { name, last, day: today, times: old, saved: Date.now(), phone: o.phone }); continue; }
      now.phone ||= o.phone;
      const since = now.times;
      now.times = [...old];
      for (const [a, b] of since) { const c = now.times[now.times.length - 1]; if (c && a - c[1] < GAP) c[1] = Math.max(c[1], b); else now.times.push([a, b]); }
      now.last = Math.max(now.last, last);
    }
    g.__seenReady = true;
  }).catch(() => undefined).finally(() => { g.__seenLoad = undefined; }));
}

async function save(s: Seen) {
  const { baseUrl, apiKey } = n8nConfig();
  const res = await fetch(new URL(`/api/v1/data-tables/${encodeURIComponent(TEAM_MEMBERS_TABLE)}/rows/upsert`, baseUrl), {
    method: "POST", headers: { "X-N8N-API-KEY": apiKey, "Content-Type": "application/json", Accept: "application/json" }, cache: "no-store",
    body: JSON.stringify({ filter: { type: "and", filters: [{ columnName: "name", condition: "eq", value: s.name }] }, data: { name: s.name, last_seen: new Date(s.last).toISOString(), online_today: JSON.stringify({ day: s.day, times: s.times, phone: s.phone }) }, returnData: false }),
  });
  if (!res.ok) throw new Error(`n8n returned ${res.status}`);
}

export function touchSeen(name: string) {
  if (IS_AISHA || !name) return;
  const t = Date.now(), k = name.toLowerCase();
  let s = all().get(k);
  if (!s) all().set(k, s = { name, last: t, day: dayOf(t), times: [], saved: 0 });
  if (s.left && t - s.left < 2500) return; // a request that was still on its way when he closed the app
  s.left = 0;
  mark(s, t);
  if (!g.__seenReady) { load(); return; } // never write before the older times of today are read
  if (t - s.saved < SAVE) return;
  s.saved = t;
  save(s).catch(e => console.log("[seen] " + (e instanceof Error ? e.message : e)));
}

/** v6.2: the app says itself when it is closed, so he is offline at once (older apps: after a minute). */
export function leave(name: string) {
  const s = all().get(name.toLowerCase());
  if (!s) return;
  s.left = Date.now();
  if (g.__seenReady) { s.saved = s.left; save(s).catch(() => undefined); }
}
/** What the alarm needs on his phone: v=version, n / e / b / f = notification, exact alarm, battery, full screen allowed (1 / 0). */
export function setPhone(name: string, phone: string) { const s = all().get(name.toLowerCase()); if (s) s.phone = phone; }

export const isOnline = (s: { last: number; left?: number }, now = Date.now()) => !s.left && now - s.last < ONLINE;
/** v8.0 (29 Dec 2026), what the admin sees: back within 2 minutes = still online. Alarm, cover and payment help keep the exact rule above. */
export const NEAR = 2 * 60000;
export const isNear = (s: { last: number; left?: number }, now = Date.now()) => now - Math.max(s.last, s.left || 0) <= NEAR;
export function onlineCount() { load(); let n = 0; for (const s of all().values()) if (isNear(s)) n++; return n; }
export async function seenOf(): Promise<Map<string, Seen>> { await load(); return all(); }
