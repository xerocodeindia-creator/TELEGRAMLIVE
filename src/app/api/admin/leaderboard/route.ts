import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { board } from "@/lib/board";
import { IS_AISHA } from "@/lib/brand";

export const dynamic = "force-dynamic";
/** The three tabs of the leaderboard in one answer. Admin only for now. */
export async function GET() {
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  try {
    const [today, week, month] = await Promise.all([board("today"), board("7d"), board("month")]);
    return NextResponse.json({ today, week, month }, { headers: privateJsonHeaders });
  } catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
