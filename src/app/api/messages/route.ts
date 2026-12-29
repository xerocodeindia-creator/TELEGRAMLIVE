import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { requireAdmin, jsonError, privateJsonHeaders, getSession } from "@/lib/auth";
import { n8nConfig, readRows, findByColumn } from "@/lib/n8n";
import { memberBlock } from "@/lib/team";
import { IS_AISHA } from "@/lib/brand";
import { openHelp } from "@/lib/pay-help";
import { msgCmp } from "@/lib/ui";
import { mapMessage } from "@/lib/mappers";
import { NOTE_CHAT, notesOf, clientRow, hasHistory, history, lastKnown, upToDate } from "@/lib/tq-live";

export const dynamic = "force-dynamic";

// Full history for one chat (the main dashboard feed only carries the most recent messages).
export async function GET(req: Request) {
  const practice = await training(req); if (practice) return practice;
  const session = await getSession();
  if (!session) return jsonError("Unauthorized", 401);
  const chatId = String(new URL(req.url).searchParams.get("chatId") || "").trim();
  if (!/^\d{1,24}$/.test(chatId)) return jsonError("Invalid Telegram chat ID");
  const cfg = n8nConfig();
  if (!cfg.configured) return jsonError("n8n API is not configured on the server.", 503);
  const t0 = Date.now();
  const lim = Math.min(3000, Math.max(20, Number(new URL(req.url).searchParams.get("limit")) || 150));
  // Ashish Team member: the user's row is read alongside the history (no extra wait) to apply the Done lock.
  const isMember = session.role === "member";
  // v8.0: the admin's own message to this agent, opened from the notification.
  if (!IS_AISHA && isMember && chatId === NOTE_CHAT) return NextResponse.json({ chatId, messages: notesOf(session.name).map(n => mapMessage({ id: n.t, chat_id: NOTE_CHAT, user_id: NOTE_CHAT, first_name: n.by, direction: "inbound", message_type: "text", text: n.text, event_time: new Date(n.t).toISOString(), send_status: "received" })) }, { headers: privateJsonHeaders });
  if (!IS_AISHA) {
    // v7.7 (28 Dec 2026): from the live memory. Only the first opening of a chat reads the table; ?fast=1 then gets the last known messages at once.
    try {
      await upToDate();
      const row = isMember ? clientRow(chatId) || await findByColumn(cfg.tables.clients, "client_id", chatId).catch(() => undefined) : undefined;
      const block = memberBlock(row, session.role, session.name, false);
      if (block && !(await openHelp(chatId, session.name).catch(() => undefined))) return NextResponse.json({ error: block, locked: true }, { status: 403, headers: privateJsonHeaders });
      const read = history(chatId, lim);
      if (new URL(req.url).searchParams.get("fast") === "1" && !hasHistory(chatId, lim)) {
        const part = lastKnown(chatId);
        if (part.length) { read.catch(() => undefined); return NextResponse.json({ chatId, messages: part, part: true }, { headers: privateJsonHeaders }); }
      }
      const messages = await read, ms = Date.now() - t0;
      if (ms > 300) console.log(`[messages] ${chatId} ${ms} ms rows=${messages.length}`);
      return NextResponse.json({ chatId, messages }, { headers: privateJsonHeaders });
    } catch (error) { return NextResponse.json({ error: error instanceof Error ? error.message : "Could not load chat history." }, { status: 502, headers: privateJsonHeaders }); }
  }
  const rowP = isMember ? findByColumn(cfg.tables.clients, "client_id", chatId).catch(() => undefined) : Promise.resolve(undefined);
  try {
    let rows;
    try {
      // 27 Nov 2026: newest 150 messages only (one request) instead of the whole history.
      rows = await readRows(cfg.tables.messages, {
        max: lim,
        pageSize: Math.min(lim, 250),
        filter: { type: "and", filters: [{ columnName: "chat_id", condition: "eq", value: chatId }] },
      });
    } catch {
      // Older n8n versions may not accept a filter on this endpoint: scan instead.
      rows = (await readRows(cfg.tables.messages, { max: 20000 })).filter(r => String(r.chat_id ?? r.user_id ?? "").trim() === chatId);
    }
    const block = memberBlock(await rowP, session.role, session.name, false);
    // v6.8 (Aarohi): a teammate who was asked to pay may read the chat until it is paid.
    if (block && (IS_AISHA || !(await openHelp(chatId, session.name).catch(() => undefined)))) return NextResponse.json({ error: block, locked: true }, { status: 403, headers: privateJsonHeaders });
    const messages = rows.map(mapMessage).filter(m => m.chatId === chatId).sort(msgCmp);
    console.log(`[messages] ${chatId} ${Date.now() - t0} ms rows=${messages.length}`);
    return NextResponse.json({ chatId, messages }, { headers: privateJsonHeaders });
  } catch (error) {
    return NextResponse.json({ error: error instanceof Error ? error.message : "Could not load chat history." }, { status: 502, headers: privateJsonHeaders });
  }
}
