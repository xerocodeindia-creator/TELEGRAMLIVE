import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders, reqHost, sameName } from "@/lib/auth";
import { rangeFor } from "@/lib/admin-data";
import { adminView } from "@/lib/admin-view";
import { IS_AISHA } from "@/lib/brand";
import { TRADE_FILES, tradeRows } from "@/lib/report-xlsx";
import { makeReportToken } from "@/lib/report-token";
import { goodRevenueToken } from "@/lib/revenue-pin";

export const dynamic = "force-dynamic";

export async function GET(req: Request) {
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  const u = new URL(req.url);
  const asked = u.searchParams.get("kind"), kind = asked === "revenue" || asked === "board" || (!IS_AISHA && (asked === "wallet" || asked === "earnings" || asked === "payouts" || asked === "calls" || asked === "moves")) ? asked : "";
  if (kind === "revenue" && !goodRevenueToken(req.headers.get("x-revenue-token") || "")) return jsonError("Enter the revenue password", 423);
  // v8.0: ?count=1&key=trades:… → how many trades the file will have, before it is downloaded.
  if (u.searchParams.get("count") === "1") {
    const what = (u.searchParams.get("key") || "").replace("trades:", ""), who = u.searchParams.get("member") || "";
    if (IS_AISHA || !TRADE_FILES.includes(what)) return jsonError("Not available", 404);
    try {
      const { body, lists } = await adminView(rangeFor(String(u.searchParams.get("range") || "today"), u.searchParams.get("from") || "", u.searchParams.get("to") || ""));
      const names = body.members.map(m => m.name).filter(n => !who || sameName(n, who)), n = (w: string) => tradeRows(w, lists, names).length;
      return NextResponse.json({ n: n(what), angel: n("angel"), choice: n("choice") }, { headers: privateJsonHeaders });
    } catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
  }
  const t = makeReportToken(String(u.searchParams.get("range") || "today"), u.searchParams.get("from") || "", u.searchParams.get("to") || "", (u.searchParams.get("member") || "").slice(0, 40), kind, (u.searchParams.get("key") || "").slice(0, 90), (u.searchParams.get("title") || "").slice(0, 70));
  // Behind the VPS proxy req.url has the container host, so use the host the phone asked for.
  const base = req.headers.get("x-forwarded-host") ? `https://${reqHost(req)}` : u.origin;
  return NextResponse.json({ url: `${base}/api/admin/report?t=${encodeURIComponent(t)}` }, { headers: privateJsonHeaders });
}
