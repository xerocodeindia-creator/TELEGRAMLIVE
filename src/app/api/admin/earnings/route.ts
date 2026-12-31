import { NextResponse } from "next/server";
import { requireMaster, jsonError, privateJsonHeaders } from "@/lib/auth";
import { deletedNames, listAccounts } from "@/lib/accounts";
import { IS_AISHA } from "@/lib/brand";
import { getRules } from "@/lib/breaks";
import { rangeFor } from "@/lib/admin-data";
import { earnedIn, earningsOf } from "@/lib/earn";
import { advanceIn, thisMonth } from "@/lib/payouts";
import { listMembers } from "@/lib/team";

export const dynamic = "force-dynamic";
/** What every agent made and what was cut, today and this month. */
export async function GET(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  if (!(await requireMaster())) return jsonError("Admin only", 403);
  const q = new URL(req.url).searchParams, r = rangeFor(q.get("range") || "today", q.get("from") || "", q.get("to") || ""); // v8.1: p = these dates
  try {
    const [members, accounts, rules] = await Promise.all([listMembers(), listAccounts().catch(() => []), getRules()]), agents = [], adv = async (n: string) => ({ advance: await advanceIn(n, r), monthAdvance: await advanceIn(n, thisMonth()) });
    for (const m of members) {
      const e = await earningsOf(m.name, 0), p = (await earnedIn(m.name, r)).p, on = !accounts.length || accounts.some(a => a.active && a.name.toLowerCase() === m.name.toLowerCase());
      if (on || e.month.made || e.month.cut || p.made || p.cut) agents.push({ name: m.name, ...await adv(m.name), p, today: e.today, month: e.month });
    }
    // v7.3: an agent whose ID was deleted stays here till the month is over, so nothing he earned is lost.
    for (const n of await deletedNames().catch(() => [])) { const e = await earningsOf(n, 0), p = (await earnedIn(n, r)).p; if (e.month.made || e.month.cut || p.made || p.cut) agents.push({ name: n + " (deleted)", ...await adv(n), p, today: e.today, month: e.month }); }
    agents.sort((a, b) => (b.p.made - b.p.cut) - (a.p.made - a.p.cut) || (b.month.made - b.month.cut) - (a.month.made - a.month.cut) || a.name.localeCompare(b.name));
    return NextResponse.json({ agents, rules, from: r.from, to: r.to }, { headers: privateJsonHeaders });
  } catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
