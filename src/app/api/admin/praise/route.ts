import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders, reqHost, sameName } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { praise } from "@/lib/praise";
import { listMembers } from "@/lib/team";

export const dynamic = "force-dynamic";
/** v7.3, admin only: { name } → the agent gets "Well done" in his app. */
export async function POST(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const b = await req.json().catch(() => ({})), m = (await listMembers()).find(x => sameName(x.name, String(b.name || "")));
  if (!m) return jsonError("Member not found");
  try { await praise(m.name, s.name || "Admin"); return NextResponse.json({ ok: true }, { headers: privateJsonHeaders }); }
  catch (e) { return NextResponse.json({ error: "Not sent", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders }); }
}
