import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders, reqHost } from "@/lib/auth";
import { REVENUE_ON, saveGoal } from "@/lib/revenue";

export const dynamic = "force-dynamic";

// Ashish Team v4.0 (25 Dec 2026), master admin only. POST { goal } → accounts goal per day for the home card.
export async function POST(req: Request) {
  if (!REVENUE_ON) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const goal = Math.round(Number((await req.json().catch(() => ({}))).goal));
  if (!(goal >= 1 && goal <= 100000)) return jsonError("Write a goal from 1 to 100000");
  try { await saveGoal(goal, s.name || "Admin"); return NextResponse.json({ ok: true, goal }, { headers: privateJsonHeaders }); }
  catch (e) { return NextResponse.json({ error: "Not saved", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders }); }
}
