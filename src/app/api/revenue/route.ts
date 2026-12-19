import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders, reqHost } from "@/lib/auth";
import { rangeFor, loadData } from "@/lib/admin-data";
import { REVENUE_ON, countByDay, loadSettings, cleanRates, cleanFix, saveRates, saveDayFix } from "@/lib/revenue";

export const dynamic = "force-dynamic";

// Revenue tab (19 Dec 2026). Website admin (dashboard password) or master only — never team members.
async function allowed() { const s = await getSession(); return s && s.role !== "member" ? s : null; }

// GET ?range=today|yesterday|7d|month|custom&from=&to=  →  accounts per day + app, rates, saved corrections.
export async function GET(req: Request) {
  if (!REVENUE_ON) return jsonError("Not available", 404);
  if (!(await allowed())) return jsonError("Unauthorized", 401);
  const u = new URL(req.url);
  const r = rangeFor(String(u.searchParams.get("range") || "today"), u.searchParams.get("from") || "", u.searchParams.get("to") || "");
  try {
    const [d, s] = await Promise.all([loadData(r, u.searchParams.get("fresh") === "1"), loadSettings(r)]);
    return NextResponse.json({ range: r, counts: countByDay(d.clients, r), rates: s.rates, fixes: s.fixes }, { headers: privateJsonHeaders });
  } catch (e) {
    return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders });
  }
}

// POST {type:"rates", rates:[…]}  or  {type:"day", day:"YYYY-MM-DD", fix:{app:{opened,reported,traded}}}
export async function POST(req: Request) {
  if (!REVENUE_ON) return jsonError("Not available", 404);
  const s = await allowed();
  if (!s) return jsonError("Unauthorized", 401);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied.", 403);
  const body = await req.json().catch(() => ({}));
  const by = s.name || s.role;
  try {
    if (body.type === "rates") { const rates = cleanRates(body.rates); await saveRates(rates, by); return NextResponse.json({ ok: true, rates }, { headers: privateJsonHeaders }); }
    if (body.type === "day" && /^\d{4}-\d{2}-\d{2}$/.test(String(body.day || ""))) { const fix = cleanFix(body.fix); await saveDayFix(body.day, fix, by); return NextResponse.json({ ok: true, fix }, { headers: privateJsonHeaders }); }
    return jsonError("Bad request");
  } catch (e) {
    return jsonError(e instanceof Error ? e.message : "Save failed", 502);
  }
}
