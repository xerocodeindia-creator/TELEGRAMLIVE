import { NextResponse } from "next/server";
import { rangeFor } from "@/lib/admin-data";
import { getSession, jsonError, privateJsonHeaders, reqHost } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { callerView, callsIn, saveCall, seeCaller } from "@/lib/calls";
import { loadPayMonths, payButtons } from "@/lib/pay-month";
import { praiseOf } from "@/lib/praise";

export const dynamic = "force-dynamic";
const json = (o: object, status = 200) => NextResponse.json(o, { status, headers: privateJsonHeaders });
/** v8.6. The telecaller's own numbers: ?tab=call|follow|interested|done|closed or ?q=, ?range= for the sums, ?report=1 = every call of these dates.
 *  The admin looks at one telecaller with ?name=. */
export async function GET(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession(true), q = new URL(req.url).searchParams;
  if (!s) return jsonError("Unauthorized", 401);
  const name = s.caller ? s.name : s.role === "master" ? String(q.get("name") || "") : "";
  if (!name && !(s.role === "master" && q.has("name"))) return jsonError("Telecallers only", 403);
  try {
    await loadPayMonths(); const r = rangeFor(q.get("range") || "today", q.get("from") || "", q.get("to") || "");
    if (s.caller && !req.headers.get("x-background")) seeCaller(s.name);
    if (q.get("report")) { const x = await callsIn(name, r); return json({ name, pm: payButtons(), from: r.from, to: r.to, p: x.p, days: x.days, list: x.list.filter(c => c.result !== "undo").slice(0, 500), all: x.p.calls }); }
    return json({ ...await callerView(name, { tab: String(q.get("tab") || "call"), q: String(q.get("q") || "").slice(0, 60), r }), pm: payButtons(), notify: await praiseOf(name, "notify").catch(() => undefined), praise: await praiseOf(name).catch(() => undefined) });
  } catch (e) { console.log("[calls] " + (e instanceof Error ? e.message : e)); return json({ error: "Could not load, try again" }, 502); }
}
/** { id, result, app, note, next } after a call. Answers with the new list. */
export async function POST(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession(true);
  if (!s) return jsonError("Unauthorized", 401);
  if (!s.caller) return jsonError("Telecallers only", 403);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const b = await req.json().catch(() => ({}));
  try { seeCaller(s.name); const bad = await saveCall(s.name, b); return bad ? jsonError(bad) : json({ ok: true }); }
  catch (e) { console.log("[calls] " + (e instanceof Error ? e.message : e)); return json({ error: "Not saved, try again" }, 502); }
}
