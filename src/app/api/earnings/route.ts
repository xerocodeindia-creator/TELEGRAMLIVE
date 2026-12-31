import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { getRules } from "@/lib/breaks";
import { dutyFor } from "@/lib/duty";
import { rangeFor } from "@/lib/admin-data";
import { earnedIn, earningsOf } from "@/lib/earn";
import { loadPayMonths, payButtons } from "@/lib/pay-month";
import { advanceIn, payouts, payViews, salaryFor, thisMonth } from "@/lib/payouts";
import { upi } from "@/lib/pay-help";

export const dynamic = "force-dynamic";
/** He asked for it only on this one ID (1 Jan 2027). */
const LOCKED = ["ansh"], PIN = "0000";
/** An agent's own earnings and cuts; the admin can look at one agent with ?name=. */
export async function GET(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession(true);
  if (!s) return jsonError("Unauthorized", 401);
  const name = s.role === "member" ? s.name : s.role === "master" ? String(new URL(req.url).searchParams.get("name") || "") : "";
  if (!name) return jsonError("Not available", 403);
  // v8.6: on this ID the amounts stay hidden until the 4 digits are typed on the phone.
  if (s.role === "member" && LOCKED.includes(name.toLowerCase())) {
    const pin = req.headers.get("x-earn-pin") || "";
    if (pin !== PIN) return NextResponse.json(pin ? { error: "Wrong password" } : { name, locked: true, now: Date.now(), duty: await dutyFor(name), upi: await upi(name) }, { status: pin ? 422 : 200, headers: privateJsonHeaders });
  }
  // v8.1: ?range=custom&from=&to= → only these dates, with every day and how the sum is made.
  await loadPayMonths();
  const q = new URL(req.url).searchParams;
  if (q.get("range")) {
    try { const r = rangeFor(q.get("range")!, q.get("from") || "", q.get("to") || ""), n = name.replace(/ \(deleted\)$/, ""), [x, advance, salary, sent] = await Promise.all([earnedIn(n, r), advanceIn(n, r), salaryFor(n, r), payouts(n, r)]); return NextResponse.json({ name, advance, salary, sent: sent.filter(p => p.kind === "advance").map(p => ({ t: p.t, amount: p.amount })), pm: payButtons(), from: r.from, to: r.to, p: x.p, days: x.days, moves: x.list.slice(0, 1500) }, { headers: privateJsonHeaders }); }
    catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
  }
  try { const [e, rules, duty, u, advance] = await Promise.all([earningsOf(name), getRules(), dutyFor(name), upi(name), advanceIn(name, thisMonth())]); return NextResponse.json({ name, advance, pays: await payViews(name), now: Date.now(), ...e, rules, duty, upi: u }, { headers: privateJsonHeaders }); }
  catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
