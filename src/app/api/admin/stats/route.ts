import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { rangeFor } from "@/lib/admin-data";
import { adminView, allRanges } from "@/lib/admin-view";
import { REVENUE_ON, loadGoal } from "@/lib/revenue";
import { pace } from "@/lib/pace";
import { photoVersions } from "@/lib/photos";
import { IS_AISHA } from "@/lib/brand";
import { onlineCount } from "@/lib/seen";
import { memberLive } from "@/lib/member-live";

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
    // v5.0: ?range=all → the four ranges of the buttons in one answer.
    if (u.searchParams.get("range") === "all") {
      const [all, goal, now, photos, live] = await Promise.all([allRanges(), REVENUE_ON ? loadGoal() : undefined, IS_AISHA ? undefined : pace().catch(() => undefined), IS_AISHA ? undefined : photoVersions(), memberLive()]);
      console.log(`[admin-stats] all ${Date.now() - t0} ms`);
      return NextResponse.json({ all, goal, pace: now, photos, live, online: IS_AISHA ? undefined : onlineCount(), ms: Date.now() - t0 }, { headers: privateJsonHeaders });
    }
    const [{ body }, goal, live] = await Promise.all([adminView(r, u.searchParams.get("fresh") === "1"), REVENUE_ON ? loadGoal() : undefined, memberLive()]);
    console.log(`[admin-stats] ${r.from}..${r.to} ${Date.now() - t0} ms`);
    return NextResponse.json({ ...body, goal, live, ms: Date.now() - t0 }, { headers: privateJsonHeaders });
  } catch (e) {
    return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders });
  }
}
