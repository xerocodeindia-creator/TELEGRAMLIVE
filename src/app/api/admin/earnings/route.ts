import { NextResponse } from "next/server";
import { requireMaster, jsonError, privateJsonHeaders } from "@/lib/auth";
import { deletedNames, listAccounts } from "@/lib/accounts";
import { IS_AISHA } from "@/lib/brand";
import { getRules } from "@/lib/breaks";
import { earningsOf } from "@/lib/earn";
import { listMembers } from "@/lib/team";

export const dynamic = "force-dynamic";
/** What every agent made and what was cut, today and this month. */
export async function GET() {
  if (IS_AISHA) return jsonError("Not available", 404);
  if (!(await requireMaster())) return jsonError("Admin only", 403);
  try {
    const [members, accounts, rules] = await Promise.all([listMembers(), listAccounts().catch(() => []), getRules()]), agents = [];
    for (const m of members) {
      const e = await earningsOf(m.name, 0), on = !accounts.length || accounts.some(a => a.active && a.name.toLowerCase() === m.name.toLowerCase());
      if (on || e.month.made || e.month.cut) agents.push({ name: m.name, today: e.today, month: e.month });
    }
    // v7.3: an agent whose ID was deleted stays here till the month is over, so nothing he earned is lost.
    for (const n of await deletedNames().catch(() => [])) { const e = await earningsOf(n, 0); if (e.month.made || e.month.cut) agents.push({ name: n + " (deleted)", today: e.today, month: e.month }); }
    agents.sort((a, b) => (b.month.made - b.month.cut) - (a.month.made - a.month.cut) || a.name.localeCompare(b.name));
    return NextResponse.json({ agents, rules }, { headers: privateJsonHeaders });
  } catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
