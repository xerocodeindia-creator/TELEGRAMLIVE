import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders, reqHost } from "@/lib/auth";
import { rangeFor, loadData, istDay } from "@/lib/admin-data";
import { REVENUE_ON, cleanRates, computeRevenue, countByDay, loadSettings, saveRates } from "@/lib/revenue";
import { pace } from "@/lib/pace";
import { checkPin, goodPin, goodRevenueToken, makeRevenueToken, savePin } from "@/lib/revenue-pin";

export const dynamic = "force-dynamic";

// Ashish Team v4.0 (25 Dec 2026), master admin only: the Revenue screen of the app, behind its own password.
// POST {action:"open", pin} → {token} (30 min; the app keeps it only while the screen is open)
// GET ?range=… with header X-Revenue-Token → totals, apps, days, rates
// POST {action:"rates", rates} + token   ·   POST {action:"change", pin, newPin}
const LOCKED = "Enter the revenue password";

export async function GET(req: Request) {
  if (!REVENUE_ON) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  if (!goodRevenueToken(req.headers.get("x-revenue-token") || "")) return jsonError(LOCKED, 423);
  const u = new URL(req.url);
  const r = rangeFor(String(u.searchParams.get("range") || "today"), u.searchParams.get("from") || "", u.searchParams.get("to") || "");
  try {
    // The bars always show 7 days ending on the last day of the range, also when one day is chosen.
    const week = istDay(Date.parse(r.to + "T12:00:00Z") - 6 * 86400000), wide = { ...r, from: week < r.from ? week : r.from };
    const [d, set] = await Promise.all([loadData(wide), loadSettings(wide)]);
    const counts = countByDay(d.clients, wide), v = computeRevenue(r, counts, set.rates, set.fixes);
    // v6.0: today only, about how much by 12 AM = the same money per account for the accounts expected by midnight.
    const day = istDay(Date.now()), p = r.from === day && r.to === day && v.opened ? await pace().catch(() => null) : null;
    const till = p ? Math.round(v.total * Math.max(1, p.expected / v.opened)) : undefined;
    return NextResponse.json({ range: r, total: v.total, tradeRs: v.tradeRs, till, opened: v.opened, apps: v.apps, days: computeRevenue({ ...r, from: week }, counts, set.rates, set.fixes).days, rates: set.rates }, { headers: privateJsonHeaders });
  } catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}

export async function POST(req: Request) {
  if (!REVENUE_ON) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const b = await req.json().catch(() => ({}));
  try {
    if (b.action === "rates") {
      if (!goodRevenueToken(req.headers.get("x-revenue-token") || "")) return jsonError(LOCKED, 423);
      if (!Array.isArray(b.rates) || !b.rates.length) return jsonError("No rates");
      const rates = cleanRates(b.rates); await saveRates(rates, s.name || "Admin");
      return NextResponse.json({ ok: true, rates }, { headers: privateJsonHeaders });
    }
    if (b.action === "open" || b.action === "change") {
      if (b.action === "change" && !goodPin(String(b.newPin || ""))) return jsonError("New password must be 6 numbers");
      const wrong = await checkPin(String(b.pin || ""));
      if (wrong) { console.log(`[revenue-pin] ${wrong} (${s.name})`); return jsonError(wrong, 422); }
      if (b.action === "change") { await savePin(String(b.newPin), s.name || "Admin"); console.log(`[revenue-pin] changed by ${s.name}`); }
      return NextResponse.json({ ok: true, token: makeRevenueToken() }, { headers: privateJsonHeaders });
    }
    return jsonError("Bad request");
  } catch (e) { return NextResponse.json({ error: "Not saved", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders }); }
}
