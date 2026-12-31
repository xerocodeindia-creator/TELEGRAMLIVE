import crypto from "node:crypto";
import { n8nConfig, listRows, readRows, type Row } from "@/lib/n8n";
import { toMillis, mapMessage } from "@/lib/mappers";
import { IS_AISHA } from "@/lib/brand";
import { noteReply } from "@/lib/reply-times";
import { shareChats } from "@/lib/chat-share";
import { hasMoves, movedTo } from "@/lib/assign-patch";
import { ownerOf } from "@/lib/team";
import { TRADE_APPS_ON, parseTrades } from "@/lib/trade-apps";
import { msgCmp } from "@/lib/ui";
import { OLD_CUT, isOld, loadOld, release } from "@/lib/old-chats";

// ASHISH TEAM v7.7 (28 Dec 2026): the chats live in the memory of the server. While somebody has the app open, two small reads a second
// bring only what is new (messages after the last id, clients changed since the last look). Before, every phone made the server read all
// 3,700 clients again every 4 seconds (1.3 – 8.7 s each). Phones wait on /api/live and hear of a change at once. Aarohi only.
const IST = 5.5 * 3600 * 1000, PER_CHAT = 12, FULL = 10 * 60000, HIST = 400;
export const istDay = (t: number) => new Date(t + IST).toISOString().slice(0, 10);
export const monthNow = () => istDay(Date.now()).slice(0, 8) + "01";
export type Msg = ReturnType<typeof mapMessage>;
export type TqUser = { id: string; name: string; phone: string; apps: string[]; bonus: string; tradeStatus: string; tradeStatusAt: string; tradeStatusBy: string; tradeCampaign: string; trades?: Record<string, string>; last: { text: string; direction: string; time: string } | null; lastTime: number; unread: number; waitFrom?: number; assignedTo: string; locked?: boolean };

const doneTasks = (r: Row): string[] => { try { const v = JSON.parse(String(r.completed_tasks || "[]")); return Array.isArray(v) ? v.map(String) : []; } catch { return []; } };
/** In the list: a bonus user, or his first account was approved this month. */
export function qualifies(r: Row, monthKey: string) {
  if (!/^\d+$/.test(String(r.client_id || ""))) return false;
  if (r.bonus_status) return true;
  const ts = [r.task_1_completed_at, r.task_2_completed_at, r.task_3_completed_at].map(toMillis).filter(Boolean);
  const day = ts.length ? istDay(Math.min(...ts)) : "";
  return !!day && day >= monthKey && doneTasks(r).some(t => t === "task_1_angel_one" || t === "task_2_choice_finx" || t === "task_2_5paisa" || t === "task_3" || t === "task_3_hdfc");
}
/** One line of the list. `rows`: his last messages, any order. */
export function userOf(r: Row, rows: Row[], quick = false): TqUser {
  const id = String(r.client_id || ""), completed = doneTasks(r), bonus = String(r.bonus_status || "");
  const list = rows.map(mapMessage).sort((a, b) => a.id - b.id), last = list[list.length - 1];
  let lastOut = -1;
  for (let i = list.length - 1; i >= 0; i--) if (list[i].direction !== "in") { lastOut = i; break; }
  const unread = list.slice(lastOut + 1).filter(m => m.direction === "in").length;
  // Ashish Team (24 Dec 2026): "Replied" = a message from the user after the last bonus message (bonus_status is set to
  // step2 / angel already when the message is sent, so it cannot say who answered).
  let shownBonus = bonus;
  if (!IS_AISHA && bonus && !quick) {
    const lastIn = Math.max(0, ...list.filter(m => m.direction === "in").map(m => toMillis(m.time)));
    const sent = [...list].reverse().find(m => m.direction !== "in" && String(m.text || "").includes("Bonus Ready"));
    if (lastIn) noteReply(id, lastIn);
    shownBonus = lastIn > (sent ? toMillis(sent.time) : 0) ? "step2" : "step1";
  }
  return {
    id,
    name: String(r.first_name || "Telegram user"),
    phone: r.phone_number ? String(r.phone_number) : "",
    apps: (IS_AISHA
      ? [completed.includes("task_2_choice_finx") ? "Choice" : "", completed.includes("task_1_angel_one") ? "HDFC" : "", completed.includes("task_3") ? "3rd (Axis)" : ""]
      : [completed.includes("task_1_angel_one") ? "Angel One" : "", completed.includes("task_2_5paisa") ? "5paisa Alpha" : completed.includes("task_2_choice_finx") ? "Choice FinX" : "", completed.includes("task_3_5paisa") ? "5paisa" : "", completed.includes("task_3_hdfc") ? "HDFC SKY" : completed.includes("task_3") ? "Bajaj" : ""]).filter(Boolean),
    bonus: shownBonus,
    // "" = in the Trade Qualified list; "done" / "not_interested" = moved out by the team.
    tradeStatus: String(r.trade_status || ""),
    tradeStatusAt: String(r.trade_status_at || ""),
    tradeStatusBy: String(r.trade_status_by || ""),
    tradeCampaign: String(r.trade_campaign || ""),
    // Ashish Team (2 Dec 2026): app → pending / payment_sent / done, shown as tags on the list row.
    ...(TRADE_APPS_ON ? { trades: parseTrades(r.trade_apps) } : {}),
    last: last ? { text: last.text || (last.fileId ? "📷 Photo" : ""), direction: last.direction, time: last.time } : null,
    lastTime: last ? toMillis(last.time) : toMillis(r.updatedAt),
    unread,
    // App v7.5 (27 Dec 2026): since when he waits = his first message after our last one.
    ...(!IS_AISHA && unread ? { waitFrom: toMillis(list.slice(lastOut + 1).find(m => m.direction === "in")!.time) } : {}),
    // 2 Dec 2026: users worked before "Give users" existed have no assigned_to — the member who set their
    // Payment / Done / Not Int status owns them (same rule as memberBlock), so they show in his list.
    assignedTo: ownerOf(r),
  };
}
export const tqSort = (a: TqUser, b: TqUser) => (b.unread > 0 ? 1 : 0) - (a.unread > 0 ? 1 : 0) || b.lastTime - a.lastTime;

/** v8.0: a message of the admin to one agent. It travels like a client's message, so the phones with v7.8 show it too. */
type Note = { seq: number; t: number; name: string; by: string; text: string };
export const NOTE_CHAT = "1";
type Entry = { row: Row; u: TqUser; json: string };
type Hist = { msgs: Msg[]; lim: number; at: number; load?: Promise<void>; extra: Msg[] };
type State = {
  clients: Map<string, Entry>; month: string; fullAt: number; upd: number; full?: Promise<void>;
  byChat: Map<string, Row[]>; maxId: number; ids: Set<number>;
  hist: Map<string, Hist>; changed: Map<string, number>; seq: number; epoch: string;
  news: { seq: number; id: number; chat: string }[]; nseq: number; base: number; bg: number; notes?: Note[];
  at: number; from: number; act: number; loop: boolean; run?: Promise<void>; cold?: Promise<void>; ready: boolean; wait: Set<() => void>;
};
const g = globalThis as unknown as { __tqLive?: State };
const S = (): State => (g.__tqLive ||= { clients: new Map(), month: "", fullAt: 0, upd: 0, byChat: new Map(), maxId: 0, ids: new Set(), hist: new Map(), changed: new Map(), seq: 0, epoch: Date.now().toString(36), news: [], nseq: 0, base: 0, bg: 0, at: 0, from: 0, act: 0, loop: false, ready: false, wait: new Set() });

async function inBatches<T>(items: T[], size: number, fn: (x: T) => Promise<void>) { for (let i = 0; i < items.length; i += size) await Promise.all(items.slice(i, i + size).map(fn)); }
const eq = (columnName: string, value: string) => ({ columnName, condition: "eq", value });
async function lastOf(id: string): Promise<Row[]> { return (await listRows(n8nConfig().tables.messages, { limit: PER_CHAT, sortBy: "id:desc", filter: { type: "and", filters: [eq("chat_id", id)] } })).rows; }
const chatOf = (r: Row) => String(r.chat_id ?? r.user_id ?? "").trim();

function clientsFilter(month: string) {
  const iso = new Date(Date.parse(month + "T00:00:00Z") - IST).toISOString();
  return { type: "or", filters: [{ columnName: "bonus_status", condition: "isNotEmpty", value: null }, ...["task_1_completed_at", "task_2_completed_at", "task_3_completed_at"].map(c => ({ columnName: c, condition: "gte", value: iso }))] };
}
const stamp = (r: Row) => toMillis(r.updatedAt);

/** Puts one client into the list (or out of it); true = something the phones show is different. */
function put(s: State, r: Row): boolean {
  const id = String(r.client_id || ""), old = s.clients.get(id);
  if (!qualifies(r, s.month)) { if (!old) return false; s.clients.delete(id); s.changed.set(id, ++s.seq); return true; }
  const u = userOf(r, s.byChat.get(id) || []), json = JSON.stringify(u);
  s.clients.set(id, { row: r, u, json });
  if (old?.json === json) return false;
  s.changed.set(id, ++s.seq);
  return true;
}
/** Every client again: at the start, then every 10 minutes behind the scenes (a deleted row is noticed only here). */
async function readAll(s: State) {
  for (const id of await loadOld()) if (s.clients.has(id)) s.changed.set(id, ++s.seq);
  const month = monthNow(), from = Date.now(), table = n8nConfig().tables.clients;
  const rows = (await readRows(table, { filter: clientsFilter(month), max: 6000 }).catch(() => readRows(table, {}))).filter(r => qualifies(r, month));
  const ids = new Set(rows.map(r => String(r.client_id))), missing = rows.filter(r => !s.byChat.has(String(r.client_id)));
  if (s.ready) await fill(s, missing.map(r => String(r.client_id)));
  s.month = month;
  for (const r of rows) { const old = s.clients.get(String(r.client_id)); if (!old || stamp(r) >= stamp(old.row)) put(s, r); s.upd = Math.max(s.upd, stamp(r)); }
  if (rows.length) for (const [id, e] of [...s.clients]) if (!ids.has(id) && stamp(e.row) < from - 60000) { s.clients.delete(id); s.changed.set(id, ++s.seq); }
  s.fullAt = Date.now();
}
/** Last messages of chats not in memory yet. */
async function fill(s: State, ids: string[]) {
  await inBatches(ids, 40, async id => { const l = await lastOf(id).catch(() => null); if (l) s.byChat.set(id, merged(s.byChat.get(id), l)); });
}
const merged = (a: Row[] | undefined, b: Row[]) => { if (!a?.length) return b; const have = new Set(a.map(r => Number(r.id))); return [...a, ...b.filter(r => !have.has(Number(r.id)))].sort((x, y) => Number(y.id) - Number(x.id)).slice(0, PER_CHAT); };

/** An old chat whose user wrote again comes back into the app. */
function comeBack(s: State, ids: Iterable<string>) {
  const l = [...ids].filter(id => isOld(id) && (s.byChat.get(id) || []).some(r => String(r.direction || "") === "inbound" && (toMillis(r.event_time) || toMillis(r.createdAt)) >= OLD_CUT));
  for (const id of l) s.changed.set(id, ++s.seq);
  if (l.length) void release(l);
}
/** The very first read after a server start (about 3 minutes, as before). */
async function cold(s: State) {
  const t0 = Date.now(), table = n8nConfig().tables.messages;
  const top = (await listRows(table, { limit: 1, sortBy: "id:desc" })).rows[0];
  await readAll(s);
  const ids = [...s.clients.keys()], groups: string[][] = [];
  for (let i = 0; i < ids.length; i += 5) groups.push(ids.slice(i, i + 5));
  // v5.0: five chats per request. A chat that got no line because others filled the page is read alone.
  await inBatches(groups, 40, async gr => {
    const { rows } = await listRows(table, { limit: 250, sortBy: "id:desc", filter: { type: "or", filters: gr.map(id => eq("chat_id", id)) } }).catch(() => ({ rows: null as Row[] | null }));
    for (const id of gr) s.byChat.set(id, (rows || []).filter(r => chatOf(r) === id).slice(0, PER_CHAT));
    if (rows && rows.length < 250) return;
    await Promise.all(gr.filter(id => (s.byChat.get(id) || []).length < PER_CHAT).map(async id => { s.byChat.set(id, await lastOf(id).catch(() => [])); }));
  });
  s.maxId = s.base = Number(top?.id) || 0;
  for (const e of [...s.clients.values()]) put(s, e.row);
  comeBack(s, s.clients.keys());
  s.ready = true;
  console.log(`[live] cold ${Date.now() - t0} ms clients=${s.clients.size}`);
}

/** New messages. The last 40 ids are looked at again: a line that was written at the same moment can become visible a little later. */
async function pollMessages(s: State): Promise<Set<string>> {
  const touched = new Set<string>(), floor = s.maxId - 40, max = 5000;
  const rows = await readRows(n8nConfig().tables.messages, { pageSize: 60, max, sortBy: "id:desc", stop: r => Number(r.id) <= floor });
  if (rows.length >= max) s.hist.clear();
  for (const r of rows.reverse()) {
    const n = Number(r.id), id = chatOf(r);
    if (!n || s.ids.has(n)) continue;
    s.ids.add(n);
    const list = s.byChat.get(id);
    if (list && !list.some(x => Number(x.id) === n)) { s.byChat.set(id, merged(list, [r])); touched.add(id); }
    const h = s.hist.get(id);
    if (h && !h.msgs.some(m => m.id === n)) { const m = mapMessage(r); if (h.load) h.extra.push(m); h.msgs.push(m); h.msgs.sort(msgCmp); touched.add(id); }
    if (n > s.base && String(r.direction || "") === "inbound") s.news.push({ seq: ++s.nseq, id: n, chat: id }); // v7.8: for the notifications of the agents
    if (n > s.maxId) s.maxId = n;
  }
  if (s.news.length > 8000) s.news.splice(0, 2000);
  if (s.ids.size > 6000) s.ids = new Set([...s.ids].sort((a, b) => b - a).slice(0, 1000));
  return touched;
}
/** Clients whose row changed since the last look. */
async function pollClients(s: State): Promise<Row[]> {
  const floor = s.upd - 3000;
  const rows = await readRows(n8nConfig().tables.clients, { pageSize: 60, max: 3000, sortBy: "updatedAt:desc", stop: r => stamp(r) < floor });
  for (let i = 1; i < rows.length; i++) if (stamp(rows[i]) > stamp(rows[i - 1])) throw new Error("not sorted by updatedAt");
  return rows.filter(r => { const old = s.clients.get(String(r.client_id || "")); return !old || stamp(r) !== stamp(old.row) || String(r.updatedAt) !== String(old.row.updatedAt); });
}
let noted = 0;
async function once(s: State) {
  if (!s.ready) { await (s.cold ||= cold(s).finally(() => { s.cold = undefined; })); }
  const t0 = Date.now();
  if (s.month !== monthNow()) await readAll(s);
  else if (t0 - s.fullAt > FULL && !s.full) s.full = readAll(s).catch(e => { s.fullAt = Date.now() - FULL + 60000; console.log("[live] full " + (e instanceof Error ? e.message : e)); }).finally(() => { s.full = undefined; });
  let slow = false;
  const [touched, rows] = await Promise.all([pollMessages(s), pollClients(s).catch(async e => { slow = true; if (t0 - noted > 600000) { noted = t0; console.log("[live] clients, all read: " + (e instanceof Error ? e.message : e)); } await readAll(s); return [] as Row[]; })]);
  const fresh = rows.filter(r => qualifies(r, s.month) && !s.byChat.has(String(r.client_id)));
  if (fresh.length) await fill(s, fresh.map(r => String(r.client_id)));
  const before = s.seq;
  for (const r of rows) { put(s, r); s.upd = Math.max(s.upd, stamp(r)); }
  for (const id of touched) { const e = s.clients.get(id); if (e) put(s, e.row); }
  comeBack(s, touched);
  shareChats(s.byChat, shown(s), t0);
  s.at = Date.now(); s.from = t0;
  const ms = s.at - t0;
  if (ms > 1500 || (slow && ms > 500)) console.log(`[live] ${ms} ms new=${touched.size} clients=${rows.length}`);
  if (s.seq !== before || touched.size) wake(s);
}
const wake = (s: State) => { const l = [...s.wait]; s.wait.clear(); for (const f of l) f(); };
/** One look now. `after`: a look that began before is not enough (something was just saved). */
export async function look(after = false): Promise<void> {
  const s = S();
  if (!after && s.ready && Date.now() - s.at < 700) return;
  if (s.run) { await s.run.catch(() => undefined); if (!after && Date.now() - s.at < 3000) return; if (s.run) return s.run; }
  return (s.run = once(s).finally(() => { s.run = undefined; }));
}
/** Somebody has the app open: look every second until a minute after the last sign of him. */
export function active() {
  S().act = Date.now(); startLoop();
}
/** v7.8: an agent's phone only waits for notifications (the app is closed): a look every 3 seconds is enough. */
export function waiting() { S().bg = Date.now(); startLoop(); }
function startLoop() {
  const s = S();
  if (s.loop || IS_AISHA) return;
  s.loop = true;
  void (async () => {
    let bad = 0;
    try {
      while (Date.now() - S().act < 60000 || Date.now() - S().bg < 90000) {
        const t = Date.now();
        try { await look(); bad = 0; } catch (e) { if (bad++ % 20 === 0) console.log("[live] " + (e instanceof Error ? e.message : e)); }
        const took = Date.now() - t;
        await new Promise(r => setTimeout(r, bad ? Math.min(10000, 1000 * bad) : Math.max(500, 1000 - took, took / 2)));
        while (Date.now() - S().act >= 60000 && Date.now() - t < 3000) await new Promise(r => setTimeout(r, 250)); // nobody has the app open; opening it ends the pause
      }
    } finally { S().loop = false; }
  })();
}
export const ready = () => S().ready;
const current = () => { const s = S(); return s.ready && Date.now() - s.at < 5000; };
/** Not older than 5 seconds; after a pause it looks first (two small reads). */
export async function upToDate() {
  active();
  if (!S().ready) { look().catch(() => undefined); return; } // the first read takes minutes: nobody waits for it, history() then reads the table
  if (!current()) await look().catch(() => undefined);
}

const shown = (s: State) => [...s.clients.values()].map(e => e.u).filter(u => !isOld(u.id));
/** The whole list as the phones get it. */
export function body() {
  const s = S();
  return { users: shown(s).sort(tqSort), month: s.month, serverTime: new Date().toISOString(), readAt: s.from, live: mark() };
}
export const mark = () => { const s = S(); return `${s.epoch}.${s.seq}`; };
/** Users that changed after `since`; null = the phone has to load the whole list. */
export function changesSince(since: string): { users: TqUser[]; ids: string[] } | null {
  const s = S(), [epoch, n] = String(since).split("."), from = Number(n);
  if (!s.ready || epoch !== s.epoch || !Number.isInteger(from) || from > s.seq) return null;
  const ids: string[] = [];
  if (from < s.seq) for (const [id, q] of s.changed) if (q > from) ids.push(id);
  return { ids, users: ids.map(id => isOld(id) ? undefined : s.clients.get(id)?.u).filter((u): u is TqUser => !!u).sort(tqSort) };
}
export function readTime() { return S().from; }
/** Resolves with the next change, or after `ms`. */
export function nextChange(ms: number, signal?: AbortSignal) {
  const s = S();
  return new Promise<void>(done => {
    const end = () => { clearTimeout(t); s.wait.delete(end); signal?.removeEventListener("abort", end); done(); };
    const t = setTimeout(end, ms); s.wait.add(end); signal?.addEventListener("abort", end);
  });
}

/** His row as last read (with a new owner laid over it), only when it is up to date. */
export function clientRow(id: string): Row | undefined {
  const s = S(), e = current() ? s.clients.get(id) : undefined;
  if (!e) return undefined;
  const to = hasMoves(s.from) ? movedTo(id, s.from) : undefined;
  return to === undefined ? e.row : { ...e.row, assigned_to: to };
}

async function loadHist(id: string, lim: number, h: Hist) {
  const rows = await readRows(n8nConfig().tables.messages, { max: lim, pageSize: Math.min(lim, 250), filter: { type: "and", filters: [eq("chat_id", id)] } });
  const msgs = rows.map(mapMessage).filter(m => m.chatId === id), have = new Set(msgs.map(m => m.id)), more = [...h.extra, ...(S().byChat.get(id) || []).map(mapMessage)];
  for (const m of more) if (!have.has(m.id)) { have.add(m.id); msgs.push(m); }
  h.msgs = msgs.sort(msgCmp); h.lim = lim; h.at = Date.now();
}
/** The messages of one chat. The first time from the table, then from memory; the memory is checked again every 2 minutes. */
export async function history(id: string, lim: number): Promise<Msg[]> {
  const s = S();
  let h = s.hist.get(id);
  if (h) { s.hist.delete(id); s.hist.set(id, h); }
  else { h = { msgs: [], lim: 0, at: 0, extra: [] }; s.hist.set(id, h); if (s.hist.size > HIST) s.hist.delete(s.hist.keys().next().value as string); }
  const it = h;
  const load = () => (it.load ||= loadHist(id, Math.max(lim, it.lim), it).finally(() => { it.load = undefined; it.extra = []; }));
  if (!s.ready || Date.now() - s.at > 10000) { try { it.load = undefined; await load(); } catch (e) { s.hist.delete(id); throw e; } } // nothing is watched right now
  else if (it.lim < lim) { if (it.load) await it.load.catch(() => undefined); if (it.lim < lim) try { await load(); } catch (e) { if (!it.lim) s.hist.delete(id); throw e; } }
  else if (Date.now() - it.at > 120000) load().catch(() => undefined);
  return it.msgs.length > lim ? it.msgs.slice(-lim) : it.msgs;
}
export const hasHistory = (id: string, lim: number) => (S().hist.get(id)?.lim || 0) >= lim;
/** The last messages known from the list, for the first moment of a chat nobody opened yet. */
export const lastKnown = (id: string): Msg[] => (S().byChat.get(id) || []).map(mapMessage).filter(m => m.chatId === id).sort(msgCmp);
export const newestId = (l: Msg[]) => l.reduce((n, m) => Math.max(n, m.id), 0);
export const short = (x: unknown) => crypto.createHash("sha1").update(JSON.stringify(x ?? null)).digest("hex").slice(0, 12);

// ---------- v7.8 (29 Dec 2026): messages for the notifications of an agent ----------

export type News = { id: string; name: string; phone: string; apps: string[]; tradeStatus: string; tradeStatusAt: string; tradeStatusBy: string; tradeCampaign: string; trades?: Record<string, string>; items: { id: number; text: string; time: string }[] };
const nameKey = (n: string) => n.replace(/\s+/g, " ").trim().toLowerCase();
export function addNote(name: string, by: string, text: string) {
  const s = S(), day = Date.now() - 86400000;
  s.notes = [...(s.notes || []).filter(n => n.t > day).slice(-200), { seq: ++s.nseq, t: Date.now(), name: nameKey(name), by, text }];
  wake(s);
}
export const notesOf = (name: string) => (S().notes || []).filter(n => n.name === nameKey(name));
/** What his clients in Activate and Payment wrote after `cur` and nobody answered yet. Done and Not interested never come.
 *  `cur` = "" (new phone): only from now on. After a server start the message id in `cur` is used. */
export function newsFor(name: string, cur: string): { cur: string; chats: News[] } {
  const s = S(), now = `${s.epoch}.${s.nseq}.${s.maxId}`, m = /^([a-z0-9]+)\.(\d+)\.(\d+)$/.exec(cur);
  if (!m || now === cur) return { cur: now, chats: [] };
  const want = new Map<string, Set<number> | null>(), seq = Number(m[2]), last = Number(m[3]);
  if (m[1] === s.epoch && (s.news.length === 0 || s.news[0].seq <= seq + 1)) { for (let i = s.news.length - 1; i >= 0 && s.news[i].seq > seq; i--) { const x = s.news[i], l = want.get(x.chat) || new Set<number>(); l.add(x.id); want.set(x.chat, l); } }
  else for (const [id, l] of s.byChat) if (Number(l[0]?.id) > last) want.set(id, null);
  const chats: News[] = [], me = name.trim().toLowerCase(), moves = hasMoves(s.from);
  for (const [id, ids] of want) {
    const e = s.clients.get(id);
    if (!e || !e.row.bonus_status || !["", "payment_sent"].includes(e.u.tradeStatus)) continue;
    const owner = (moves ? movedTo(id, s.from) : undefined) ?? e.u.assignedTo;
    if (owner && owner.trim().toLowerCase() !== me) continue; // the same clients as in his list
    const rows = (s.byChat.get(id) || []).map(mapMessage), answered = rows.reduce((n, x) => x.direction !== "in" ? Math.max(n, x.id) : n, 0);
    const items = rows.filter(x => x.direction === "in" && x.id > answered && (ids ? ids.has(x.id) : x.id > last)).sort((a, b) => a.id - b.id).slice(-6)
      .map(x => ({ id: x.id, text: (x.text || (x.fileId ? "📷 Photo" : "New message")).slice(0, 400), time: x.time }));
    if (!items.length) continue;
    const u = e.u;
    chats.push({ id, name: u.name, phone: u.phone, apps: u.apps, tradeStatus: u.tradeStatus, tradeStatusAt: u.tradeStatusAt, tradeStatusBy: u.tradeStatusBy, tradeCampaign: u.tradeCampaign, trades: u.trades, items });
  }
  const out = chats.sort((a, b) => a.items[a.items.length - 1].id - b.items[b.items.length - 1].id).slice(-20);
  const notes = m[1] === s.epoch ? notesOf(name).filter(n => n.seq > seq) : [];
  if (notes.length) out.push({ id: NOTE_CHAT, name: notes[notes.length - 1].by, phone: "", apps: [], tradeStatus: "", tradeStatusAt: "", tradeStatusBy: "", tradeCampaign: "", items: notes.slice(-6).map(n => ({ id: n.t, text: n.text, time: new Date(n.t).toISOString() })) });
  return { cur: now, chats: out };
}
