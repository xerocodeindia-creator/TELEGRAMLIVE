import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { dutyFor } from "@/lib/duty";
import { leave, setPhone } from "@/lib/seen";

export const dynamic = "force-dynamic";
// The agent's phone. GET → his duty today and tomorrow. POST {away:true} → the app was just closed. POST {phone} → what the phone allows.
export async function GET(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s) return jsonError("Unauthorized", 401);
  if (s.role !== "member") return jsonError("Agents only", 403);
  try { return NextResponse.json({ name: s.name, now: Date.now(), ...(await dutyFor(s.name)) }, { headers: privateJsonHeaders }); }
  catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
export async function POST(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s) return jsonError("Unauthorized", 401);
  if (s.role !== "member") return NextResponse.json({ ok: true }, { headers: privateJsonHeaders });
  const b = await req.json().catch(() => ({}));
  if (b.phone !== undefined) setPhone(s.name, String(b.phone).replace(/[^a-z0-9.=,]/gi, "").slice(0, 60));
  if (b.away === true) leave(s.name);
  return NextResponse.json({ ok: true }, { headers: privateJsonHeaders });
}
