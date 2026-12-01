import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { rangeFor, loadData } from "@/lib/admin-data";
import { buildAdmin } from "@/lib/admin-stats";
import { listMembers } from "@/lib/team";

export const dynamic = "force-dynamic";

// Ashish Team master admin (1 Dec 2026): the people behind one number on the admin screen.
// ?range=…&key=accounts | leads | app:<App> | task:<1-3> | payment | done | notInt | bonus:<sent|replied|noReply|open|unassigned> | member:<name>:<assigned|payment|done|notInt>
// Same data and same range as /api/admin/stats, so the list always has exactly as many rows as the number.
export async function GET(req: Request) {
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError(IS_AISHA ? "Sirf admin" : "Admin only", 403);
  const u = new URL(req.url);
  const key = String(u.searchParams.get("key") || "");
  const r = rangeFor(String(u.searchParams.get("range") || "today"), u.searchParams.get("from") || "", u.searchParams.get("to") || "");
  try {
    const [d, members] = await Promise.all([loadData(r), listMembers()]);
    const { lists } = buildAdmin(d, r, members);
    if (!(key in lists)) return jsonError("Unknown list", 404);
    const rows = lists[key];
    return NextResponse.json({ key, range: r, count: rows.length, rows }, { headers: privateJsonHeaders });
  } catch (e) {
    return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders });
  }
}
