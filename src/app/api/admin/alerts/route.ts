import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders, reqHost } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { checkAlerts, cleanSet, loadAlerts, saveAlerts } from "@/lib/alerts";

export const dynamic = "force-dynamic";
export async function GET() {
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  await checkAlerts().catch(() => undefined);
  try { const k = await loadAlerts(); return NextResponse.json({ set: k.set, log: k.log }, { headers: privateJsonHeaders }); }
  catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
export async function POST(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const b = await req.json().catch(() => null);
  if (!b?.set) return jsonError("Bad request");
  try { const set = cleanSet(b.set); await saveAlerts(set, s.name || "Admin"); return NextResponse.json({ ok: true, set }, { headers: privateJsonHeaders }); }
  catch (e) { return NextResponse.json({ error: "Not saved", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders }); }
}
