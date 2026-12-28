import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { newsFor, nextChange, ready, waiting } from "@/lib/tq-live";

export const dynamic = "force-dynamic";
const seen = new Map<string, number>();

// ASHISH TEAM v7.8 (29 Dec 2026): an agent's phone waits here while the app is closed; a message of one of his clients in Activate or
// Payment is answered at once and becomes a notification. ?cur=<mark of the last answer>&wait=<seconds, at most 45>. Agents only.
export async function GET(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s) return jsonError("Unauthorized", 401);
  if (s.role !== "member") return jsonError("Agents only", 403);
  const q = new URL(req.url).searchParams, end = Date.now() + Math.min(45, Math.max(0, Number(q.get("wait")) || 0)) * 1000;
  let cur = String(q.get("cur") || "").slice(0, 60);
  waiting();
  if (!ready()) return jsonError("Starting", 503);
  if (Date.now() - (seen.get(s.name) || 0) > 10 * 60000) console.log("[news] phone of " + s.name + " is waiting for messages");
  seen.set(s.name, Date.now());
  while (true) {
    const n = newsFor(s.name, cur), left = end - Date.now();
    if (n.chats.length || !cur || left <= 50 || req.signal.aborted) return NextResponse.json(n, { headers: privateJsonHeaders });
    cur = n.cur;
    await nextChange(left, req.signal);
    seen.set(s.name, Date.now()); waiting();
  }
}
