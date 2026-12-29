import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { getRules } from "@/lib/breaks";
import { dutyFor } from "@/lib/duty";
import { rangeFor } from "@/lib/admin-data";
import { earnedIn, earningsOf } from "@/lib/earn";
import { upi } from "@/lib/pay-help";

export const dynamic = "force-dynamic";
/** An agent's own earnings and cuts; the admin can look at one agent with ?name=. */
export async function GET(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s) return jsonError("Unauthorized", 401);
  const name = s.role === "member" ? s.name : s.role === "master" ? String(new URL(req.url).searchParams.get("name") || "") : "";
  if (!name) return jsonError("Not available", 403);
  // v8.1: ?range=custom&from=&to= → only these dates, with every day and how the sum is made.
  const q = new URL(req.url).searchParams;
  if (q.get("range")) {
    try { const r = rangeFor(q.get("range")!, q.get("from") || "", q.get("to") || ""), x = await earnedIn(name.replace(/ \(deleted\)$/, ""), r); return NextResponse.json({ name, from: r.from, to: r.to, p: x.p, days: x.days, moves: x.list.slice(0, 300) }, { headers: privateJsonHeaders }); }
    catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
  }
  try { const [e, rules, duty, u] = await Promise.all([earningsOf(name), getRules(), dutyFor(name), upi(name)]); return NextResponse.json({ name, now: Date.now(), ...e, rules, duty, upi: u }, { headers: privateJsonHeaders }); }
  catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
