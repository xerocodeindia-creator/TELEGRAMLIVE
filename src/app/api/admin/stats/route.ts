import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { rangeFor, loadData } from "@/lib/admin-data";
import { buildAdmin } from "@/lib/admin-stats";
import { listMembers } from "@/lib/team";
import { REVENUE_ON, loadGoal } from "@/lib/revenue";

export const dynamic = "force-dynamic";

// Ashish Team master admin dashboard numbers (Ashish Team + Team Dhruv). ?range=today|yesterday|7d|month|custom&from=&to=
// Every number follows the chosen range (1 Dec 2026); tap a number in the app → /api/admin/list.
export async function GET(req: Request) {
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  const u = new URL(req.url);
  const r = rangeFor(String(u.searchParams.get("range") || "today"), u.searchParams.get("from") || "", u.searchParams.get("to") || "");
  const t0 = Date.now();
  try {
    const [d, members, goal] = await Promise.all([loadData(r, u.searchParams.get("fresh") === "1"), listMembers(), REVENUE_ON ? loadGoal() : undefined]);
    const { body } = buildAdmin(d, r, members);
    console.log(`[admin-stats] ${r.from}..${r.to} ${Date.now() - t0} ms clients=${d.clients.length} history=${d.history.length}`);
    return NextResponse.json({ ...body, goal, ms: Date.now() - t0 }, { headers: privateJsonHeaders });
  } catch (e) {
    return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders });
  }
}
