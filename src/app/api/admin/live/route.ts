import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { nextTrade, tradeMark } from "@/lib/trade-history";

export const dynamic = "force-dynamic";
// ASHISH TEAM v7.9 (29 Dec 2026): the admin's home page waits here; it answers the moment an agent saves a trade step (payment, done,
// not interested, put back). ?since=<mark of the last answer>. The page then reads its numbers. Admin only.
export async function GET(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  const since = new URL(req.url).searchParams.get("since") || "", end = Date.now() + 15000;
  while (tradeMark() === since && Date.now() < end && !req.signal.aborted) await nextTrade(end - Date.now(), req.signal);
  return NextResponse.json({ mark: tradeMark() }, { headers: privateJsonHeaders });
}
