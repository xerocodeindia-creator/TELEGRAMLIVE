import { training } from "@/lib/training";
import { waitUntil } from "@vercel/functions";
import { NextResponse } from "next/server";
import { requireAdmin, jsonError, privateJsonHeaders, getSession } from "@/lib/auth";
import { warmAdmin } from "@/lib/admin-data";
import { n8nConfig, readRows, listRows, type Row } from "@/lib/n8n";
import { IS_AISHA } from "@/lib/brand";
import { shareChats } from "@/lib/chat-share";
import { checkAlerts } from "@/lib/alerts";
import { startCover } from "@/lib/cover";
import { isOld, loadOld, oldCount } from "@/lib/old-chats";
import { active, body as liveBody, look, qualifies as inList, ready as liveReady, tqSort, userOf, type TqUser } from "@/lib/tq-live";
import { viewFor } from "@/lib/tq-view";

export const dynamic = "force-dynamic";

// Team app (Aisha and Aarohi): the Trade Qualified list only (same rule as the dashboard filter):
// bonus campaign users + users whose first Choice / HDFC SKY account was approved this month (IST).
// Small and fast: two filtered reads instead of the full dashboard load.
const IST = 5.5 * 3600 * 1000;
const istDay = (t: number) => new Date(t + IST).toISOString().slice(0, 10);
let cache: { at: number; body: unknown } | null = null;
let inflight: Promise<unknown> | null = null;
// Speed (Ashish Team v5.0, 25 Dec 2026), only for the admin: he gets the kept list at once and a new read runs behind it.
// Right after a server start (before: up to 200 s of waiting) his list comes without last messages first. Team members: as before.
const SWR = !IS_AISHA;
let quickBody: { at: number; body: any } | null = null;

// Messages per Trade Qualified user (27 Nov 2026): the old version read every message of the last 72 h
// (37k rows after the follow-ups started, 134 s cold) and the app gave up after 60 s, showing 0 users.
// Now: cold = the last PER_CHAT messages of each TQ user (filtered reads, in parallel);
// warm = only rows newer than the last id seen, added to the chats we track.
const PER_CHAT = 12;
type ChatCache = { byChat: Map<string, Row[]>; maxId: number; at: number };
let chatCache: ChatCache | null = null;

async function lastMessagesFor(tableId: string, chatId: string): Promise<Row[]> {
  const { rows } = await listRows(tableId, { limit: PER_CHAT, sortBy: "id:desc", filter: { type: "and", filters: [{ columnName: "chat_id", condition: "eq", value: chatId }] } });
  return rows;
}

async function inBatches<T>(items: T[], size: number, fn: (x: T) => Promise<void>) {
  for (let i = 0; i < items.length; i += size) await Promise.all(items.slice(i, i + size).map(fn));
}

async function messagesForChats(tableId: string, chatIds: string[], paths: string[]): Promise<Map<string, Row[]>> {
  const warm = chatCache && Date.now() - chatCache.at < 6 * 3600 * 1000 ? chatCache : null;
  if (warm) {
    const newer = await readRows(tableId, { pageSize: 100, max: 5000, sortBy: "id:desc", stop: row => Number(row.id) <= warm.maxId });
    for (const r of newer) {
      const id = String(r.chat_id ?? r.user_id ?? "").trim();
      const list = warm.byChat.get(id);
      if (list) { list.unshift(r); if (list.length > PER_CHAT) list.length = PER_CHAT; }
      if (Number(r.id) > warm.maxId) warm.maxId = Number(r.id);
    }
    const missing = chatIds.filter(id => !warm.byChat.has(id));
    await inBatches(missing, 60, async id => { warm.byChat.set(id, await lastMessagesFor(tableId, id).catch(() => [])); });
    warm.at = Date.now();
    paths.push(`msgs:+${newer.length} new-chats:${missing.length}`);
    return warm.byChat;
  }
  const top = await listRows(tableId, { limit: 1, sortBy: "id:desc" });
  const maxId = Number(top.rows[0]?.id) || 0;
  const byChat = new Map<string, Row[]>();
  // v5.0: five chats per request (before one, 2,600 requests = 200 s). A chat that got no line because others filled the page is read alone.
  if (IS_AISHA) await inBatches(chatIds, 60, async id => { byChat.set(id, await lastMessagesFor(tableId, id).catch(() => [])); });
  const groups: string[][] = [];
  if (!IS_AISHA) for (let i = 0; i < chatIds.length; i += 5) groups.push(chatIds.slice(i, i + 5));
  let alone = 0;
  await inBatches(groups, 40, async g => {
    const { rows } = await listRows(tableId, { limit: 250, sortBy: "id:desc", filter: { type: "or", filters: g.map(id => ({ columnName: "chat_id", condition: "eq", value: id })) } }).catch(() => ({ rows: null as Row[] | null }));
    for (const id of g) byChat.set(id, (rows || []).filter(r => String(r.chat_id ?? "").trim() === id).slice(0, PER_CHAT));
    if (rows && rows.length < 250) return;
    await Promise.all(g.filter(id => (byChat.get(id) || []).length < PER_CHAT).map(async id => { alone++; byChat.set(id, await lastMessagesFor(tableId, id).catch(() => [])); }));
  });
  paths.push(`alone=${alone}`);
  chatCache = { byChat, maxId, at: Date.now() };
  paths.push(`msgs:cold chats=${chatIds.length}`);
  return byChat;
}

export async function GET(req: Request) {
  const practice = await training(req); if (practice) return practice;
  startCover(); // v6.8: replies of an agent who is away go to one who is online
  const url = new URL(req.url);
  // ?warm=1 (no login): an n8n schedule calls this every few minutes so the server keeps the list ready
  // and the app opens fast. It returns only a count, never user data.
  const warmOnly = url.searchParams.get("warm") === "1";
  if (!warmOnly && !(await requireAdmin())) return jsonError("Unauthorized", 401);
  const fresh = url.searchParams.get("fresh") === "1";
  // Keep-warm ping also keeps the admin dashboard numbers ready (Ashish Team only).
  if (warmOnly) waitUntil(warmAdmin().catch(() => undefined));
  if (warmOnly && !IS_AISHA) waitUntil(checkAlerts().catch(e => console.log("[alerts] " + (e instanceof Error ? e.message : e))));
  const session = warmOnly ? null : await getSession();
  const bonusOnly = url.searchParams.get("bonusOnly") === "1";
  const asMember = String(url.searchParams.get("as") || "").trim().slice(0, 40);
  // v7.7 (28 Dec 2026): Aarohi answers from the live memory (lib/tq-live). fresh=1 = something was just saved, so one new look first.
  if (!IS_AISHA) {
    if (!warmOnly) active();
    if (!liveReady() && !warmOnly && !fresh && session?.role === "master") { // right after a server start: his list comes without last messages first
      waitUntil(look().catch(() => undefined));
      if (quickBody && Date.now() - quickBody.at < 20000) return NextResponse.json(await viewFor(quickBody.body, session, bonusOnly, asMember), { headers: privateJsonHeaders });
      return build(true);
    }
    const t = Date.now(), had = liveReady();
    try { await look(had && (fresh || warmOnly)); }
    catch (e) { if (!had) return NextResponse.json({ error: e instanceof Error ? e.message : "n8n error" }, { status: 502, headers: privateJsonHeaders }); }
    const b = liveBody();
    if (warmOnly) return NextResponse.json({ ok: true, users: b.users.length, ms: Date.now() - t }, { headers: privateJsonHeaders });
    return NextResponse.json(await viewFor(b, session, bonusOnly, asMember), { headers: privateJsonHeaders });
  }
  if (!warmOnly && !fresh && cache && Date.now() - cache.at < 3000) return NextResponse.json(await viewFor(cache.body, session, bonusOnly, asMember), { headers: privateJsonHeaders });
  // Several phones poll every few seconds: requests that arrive while a load is running wait for it instead of starting another.
  // One read at a time; whoever asks meanwhile waits for it.
  const start = (): Promise<Response> => {
    let release: (b: unknown) => void = () => undefined;
    const mine = new Promise<unknown>(res => { release = res; });
    inflight = mine;
    return build(false).finally(() => { release(cache?.body ?? null); if (inflight === mine) inflight = null; });
  };
  if (SWR && !warmOnly && !fresh && session?.role === "master") {
    const ready = cache && Date.now() - cache.at < 10 * 60000 ? cache : null; // older (n8n not answering): wait for a real read
    if (ready || !chatCache) {
      if (!inflight) waitUntil(start().catch(() => undefined));
      if (ready) return NextResponse.json(await viewFor(ready.body, session, bonusOnly, asMember), { headers: privateJsonHeaders });
      if (quickBody && Date.now() - quickBody.at < 20000) return NextResponse.json(await viewFor(quickBody.body, session, bonusOnly, asMember), { headers: privateJsonHeaders });
      return build(true);
    }
  }
  // Several phones poll every few seconds: requests that arrive while a load is running wait for it instead of starting another.
  // v6.3: right after a start the keep-warm ping waits for the running read too (before: two full reads side by side, 7 minutes instead of 3).
  if (warmOnly && !IS_AISHA && !chatCache && inflight) { await inflight.catch(() => null); return NextResponse.json({ ok: true, waited: true }, { headers: privateJsonHeaders }); }
  if (!warmOnly && !fresh && inflight) { const b = await inflight.catch(() => null); if (b) return NextResponse.json(await viewFor(b, session, bonusOnly, asMember), { headers: privateJsonHeaders }); }
  return start();
  async function build(quick: boolean) {
  const cfg = n8nConfig();
  const t0 = Date.now();
  const paths: string[] = [];
  const monthKey = istDay(Date.now()).slice(0, 8) + "01";
  const monthStartIso = new Date(Date.parse(monthKey + "T00:00:00Z") - IST).toISOString();
  try {
    const clientsFilter = { type: "or", filters: [
      { columnName: "bonus_status", condition: "isNotEmpty", value: null },
      { columnName: "task_1_completed_at", condition: "gte", value: monthStartIso },
      { columnName: "task_2_completed_at", condition: "gte", value: monthStartIso },
      // Any first task counts (Aarohi: Bajaj; Aisha: Axis Direct, live since 26 Nov).
      { columnName: "task_3_completed_at", condition: "gte", value: monthStartIso },
    ] };
    // Filtered reads are small; if this n8n version rejects a filter, fall back to plain reads (same result, slower).
    const clientRows = await readRows(cfg.tables.clients, { filter: clientsFilter, max: 5000 }).catch(e => { paths.push("clients-fallback:" + String(e).slice(0, 120)); return readRows(cfg.tables.clients, {}); });
    // Same qualification rule as below, decided first so messages are read only for these users.
    const qualifies = (r: Row) => inList(r, monthKey);
    const tqIds = (clientRows as Row[]).filter(r => /^\d+$/.test(String(r.client_id || "")) && qualifies(r)).map(r => String(r.client_id));
    if (quick) paths.push("quick");
    if (!oldCount()) await loadOld();
    const rawByChat = quick ? new Map<string, Row[]>() : await messagesForChats(cfg.tables.messages, tqIds, paths);
    const msgCount = tqIds.reduce((n, id) => n + (rawByChat.get(id)?.length || 0), 0);
    const users: TqUser[] = [];
    for (const r of clientRows as Row[]) if (qualifies(r) && !isOld(r.client_id)) users.push(userOf(r, rawByChat.get(String(r.client_id)) || [], quick));
    users.sort(tqSort);
    const body = { users, month: monthKey, serverTime: new Date().toISOString(), ...(SWR ? { readAt: t0 } : {}), ...(quick ? { partial: true } : {}) };
    const cnt = (st: string) => users.filter(u => u.tradeStatus === st).length;
    console.log(`[tq] ${Date.now() - t0} ms fresh=${fresh} clients=${clientRows.length} messages=${msgCount} users=${users.length} tq=${cnt("")} done=${cnt("done")} notint=${cnt("not_interested")} payment=${cnt("payment_sent")} ${paths.join(" ")}`);
    if (!quick && !IS_AISHA) shareChats(rawByChat, users, t0);
    if (quick) quickBody = { at: Date.now(), body }; else cache = { at: Date.now(), body };
    if (warmOnly) return NextResponse.json({ ok: true, users: users.length, ms: Date.now() - t0 }, { headers: privateJsonHeaders });
    return NextResponse.json(await viewFor(body, session, bonusOnly, asMember), { headers: privateJsonHeaders });
  } catch (error) {
    console.log(`[tq] ERROR after ${Date.now() - t0} ms: ${error instanceof Error ? error.message : String(error)}`);
    return NextResponse.json({ error: error instanceof Error ? error.message : "n8n error" }, { status: 502, headers: privateJsonHeaders });
  }
  }
}
