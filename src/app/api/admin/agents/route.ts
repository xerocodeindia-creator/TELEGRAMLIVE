import { NextResponse } from "next/server";
import { requireMaster, jsonError, privateJsonHeaders } from "@/lib/auth";
import { listAccounts } from "@/lib/accounts";
import { istDay } from "@/lib/admin-data";
import { IS_AISHA } from "@/lib/brand";
import { photoVersions } from "@/lib/photos";
import { isOnline, seenOf } from "@/lib/seen";
import { listMembers } from "@/lib/team";

export const dynamic = "force-dynamic";
// v6.1: every agent, online ones first, with last seen and today's times in the app.
export async function GET() {
  if (IS_AISHA) return jsonError("Not available", 404);
  if (!(await requireMaster())) return jsonError("Admin only", 403);
  try {
    const [members, accounts, seen, photos] = await Promise.all([listMembers(), listAccounts().catch(() => []), seenOf(), photoVersions()]);
    const now = Date.now(), today = istDay(now);
    const agents = members.map(m => {
      const s = seen.get(m.name.toLowerCase()), acc = accounts.filter(a => a.name.toLowerCase() === m.name.toLowerCase());
      const times = s && s.day === today ? s.times : [];
      return { name: m.name, online: !!s && isOnline(s, now), last: s?.last || 0, login: Date.parse(m.lastLogin) || 0, off: accounts.length > 0 && !acc.some(a => a.active), times, minutes: Math.round(times.reduce((n, [a, b]) => n + (b - a), 0) / 60000) };
    }).sort((a, b) => Number(b.online) - Number(a.online) || Number(a.off) - Number(b.off) || b.last - a.last || b.login - a.login || a.name.localeCompare(b.name));
    return NextResponse.json({ now, agents, photos }, { headers: privateJsonHeaders });
  } catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
