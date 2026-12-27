import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { openHelp } from "@/lib/pay-help";
import { memberBlock } from "@/lib/team";
import { active, changesSince, clientRow, history, mark, newestId, nextChange, readTime, ready, short } from "@/lib/tq-live";
import { viewFor } from "@/lib/tq-view";

export const dynamic = "force-dynamic";
const HOLD = 15000;

// ASHISH TEAM v7.7 (28 Dec 2026): the phone asks once and the answer comes the moment something is new (after 15 s: nothing new).
//  ?chatId=1&after=<newest message id on the phone> → { messages } | { same: true }
//  ?since=<mark of the list>&me=<sign of his own numbers>[&bonusOnly=1][&as=Name] → { live, users: changed ones, gone: ids, me, meSig } | { reset: true }
export async function GET(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s) return jsonError("Unauthorized", 401);
  const q = new URL(req.url).searchParams, end = Date.now() + HOLD, gone = () => req.signal.aborted;
  const say = (x: object) => NextResponse.json(x, { headers: privateJsonHeaders });
  active();
  if (!ready()) return jsonError("Starting", 503); // right after a server start: the phone asks as before
  const chatId = String(q.get("chatId") || "").trim();
  if (chatId) {
    if (!/^\d{1,24}$/.test(chatId)) return jsonError("Invalid Telegram chat ID");
    const after = Number(q.get("after")) || 0, lim = 150;
    while (true) {
      const block = s.role === "member" ? memberBlock(clientRow(chatId), s.role, s.name, false) : "";
      if (block && !(await openHelp(chatId, s.name).catch(() => undefined))) return NextResponse.json({ error: block, locked: true }, { status: 403, headers: privateJsonHeaders });
      const messages = await history(chatId, lim);
      if (newestId(messages) > after) return say({ chatId, messages });
      const left = end - Date.now();
      if (left <= 50 || gone()) return say({ same: true });
      await nextChange(left, req.signal);
    }
  }
  const since = String(q.get("since") || ""), had = String(q.get("me") || ""), bonusOnly = q.get("bonusOnly") === "1", as = String(q.get("as") || "").trim().slice(0, 40), began = Date.now();
  while (true) {
    const c = changesSince(since), at = mark();
    if (!c) return say({ reset: true });
    const v: any = await viewFor({ users: c.users, readAt: readTime() }, s, bonusOnly, as), sig = short(v.me);
    const left = end - Date.now(), mine = had && sig !== had && Date.now() - began > 2500; // his wallet, break or a payment asked of him
    // Changes of other agents' users are only passed on as "not yours"; alone they do not wake the phone.
    if (v.users.length || mine || left <= 50 || gone()) {
      const kept = new Set(v.users.map((u: any) => u.id));
      return say({ live: at, users: v.users, gone: c.ids.filter(id => !kept.has(id)), me: v.me, meSig: sig });
    }
    await nextChange(Math.min(left, 3000), req.signal);
  }
}
