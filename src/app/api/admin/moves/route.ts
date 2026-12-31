import { NextResponse } from "next/server";
import { jsonError, privateJsonHeaders, requireMaster } from "@/lib/auth";
import { rangeFor } from "@/lib/admin-data";
import { IS_AISHA } from "@/lib/brand";
import { autoMoves } from "@/lib/cover";

export const dynamic = "force-dynamic";
/** v8.7: the record of Auto transfer. ?range=custom&from=&to= → who gave how many, who got how many, and each one with the user's name. */
export async function GET(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  if (!(await requireMaster())) return jsonError("Admin only", 403);
  const q = new URL(req.url).searchParams, r = rangeFor(q.get("range") || "today", q.get("from") || "", q.get("to") || "");
  try {
    const l = await autoMoves(r), names = [...new Set(l.flatMap(x => [x.from, x.to]))], n = (f: (x: (typeof l)[number]) => boolean) => l.filter(f).length;
    const agents = names.map(name => ({ name, slow: n(x => x.from === name && x.why === "slow"), gone: n(x => x.from === name), got: n(x => x.to === name) })).sort((a, b) => b.slow - a.slow || b.gone - a.gone || a.name.localeCompare(b.name));
    return NextResponse.json({ total: l.length, agents, moves: l.slice(0, 300) }, { headers: privateJsonHeaders });
  } catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
