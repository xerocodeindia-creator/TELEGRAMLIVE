import { NextResponse } from "next/server";
import { requireMaster, jsonError, privateJsonHeaders } from "@/lib/auth";
import { istDay, loadData } from "@/lib/admin-data";
import { pointAt } from "@/lib/pace";

export const dynamic = "force-dynamic";
const IST = 5.5 * 3600 * 1000, DAY = 86400000;

// v6.0: accounts and leads up to one time of the day, today / yesterday / the day before, or the days asked for.
// ?at=HH:mm (default now) &days=2026-12-20,2026-12-22 (default the last three days)
export async function GET(req: Request) {
  if (!(await requireMaster())) return jsonError("Admin only", 403);
  const u = new URL(req.url), now = Date.now(), m = /^(\d{1,2}):(\d{2})$/.exec(u.searchParams.get("at") || "");
  const into = m && +m[1] < 24 && +m[2] < 60 ? (+m[1] * 60 + +m[2]) * 60000 : (now + IST) % DAY;
  const asked = String(u.searchParams.get("days") || "").split(",").filter(d => /^20\d\d-\d\d-\d\d$/.test(d) && d <= istDay(now)).slice(0, 7);
  const days = asked.length ? asked : [0, 1, 2].map(i => istDay(now - i * DAY));
  const from = [...days].sort()[0], to = [...days].sort().at(-1)!;
  try {
    const { clients } = await loadData({ from, to, label: "" });
    return NextResponse.json({ at: into, days: days.map(d => pointAt(clients, d, into)) }, { headers: privateJsonHeaders });
  } catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
