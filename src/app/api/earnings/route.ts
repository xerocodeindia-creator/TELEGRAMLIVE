import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { getRules } from "@/lib/breaks";
import { dutyFor } from "@/lib/duty";
import { earningsOf } from "@/lib/earn";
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
  try { const [e, rules, duty, u] = await Promise.all([earningsOf(name), getRules(), dutyFor(name), upi(name)]); return NextResponse.json({ name, now: Date.now(), ...e, rules, duty, upi: u }, { headers: privateJsonHeaders }); }
  catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
