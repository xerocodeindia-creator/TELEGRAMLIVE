import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { rangeFor } from "@/lib/admin-data";
import { loadPayMonths, payButtons } from "@/lib/pay-month";
import { walletIn, moves, payRates, walletOf } from "@/lib/wallet";

export const dynamic = "force-dynamic";
/** An agent's own wallet; the admin can look at one agent with ?name=. */
export async function GET(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s) return jsonError("Unauthorized", 401);
  const name = s.role === "member" ? s.name : s.role === "master" ? String(new URL(req.url).searchParams.get("name") || "") : "";
  if (!name) return jsonError("Not available", 403);
  // v8.1: ?range=custom&from=&to= → only these dates, with the sums of every day and app.
  await loadPayMonths();
  const q = new URL(req.url).searchParams;
  if (q.get("range")) {
    try { const r = rangeFor(q.get("range")!, q.get("from") || "", q.get("to") || ""), [w, x] = await Promise.all([walletOf(name), walletIn(name, r)]); return NextResponse.json({ name, ...w, pm: payButtons(), from: r.from, to: r.to, p: x.p, days: x.days, apps: x.apps, adds: x.list.filter(m => m.kind === "add").slice(0, 100), moves: x.list.slice(0, 2000) }, { headers: privateJsonHeaders }); }
    catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
  }
  try { const [w, m, rates] = await Promise.all([walletOf(name), moves(name, 1000), payRates()]); return NextResponse.json({ name, ...w, rates, moves: m }, { headers: privateJsonHeaders }); }
  catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
