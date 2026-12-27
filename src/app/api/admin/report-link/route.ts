import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders, reqHost } from "@/lib/auth";
import { makeReportToken } from "@/lib/report-token";
import { goodRevenueToken } from "@/lib/revenue-pin";

export const dynamic = "force-dynamic";

export async function GET(req: Request) {
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  const u = new URL(req.url);
  const asked = u.searchParams.get("kind"), kind = asked === "revenue" || asked === "board" ? asked : "";
  if (kind === "revenue" && !goodRevenueToken(req.headers.get("x-revenue-token") || "")) return jsonError("Enter the revenue password", 423);
  const t = makeReportToken(String(u.searchParams.get("range") || "today"), u.searchParams.get("from") || "", u.searchParams.get("to") || "", (u.searchParams.get("member") || "").slice(0, 40), kind, (u.searchParams.get("key") || "").slice(0, 90), (u.searchParams.get("title") || "").slice(0, 70));
  // Behind the VPS proxy req.url has the container host, so use the host the phone asked for.
  const base = req.headers.get("x-forwarded-host") ? `https://${reqHost(req)}` : u.origin;
  return NextResponse.json({ url: `${base}/api/admin/report?t=${encodeURIComponent(t)}` }, { headers: privateJsonHeaders });
}
