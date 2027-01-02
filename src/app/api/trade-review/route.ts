import { NextResponse } from "next/server";
import { applyReviews } from "@/lib/trade-review";

export const dynamic = "force-dynamic";
// n8n knocks here after the admin pressed Reject in Telegram. No login: the request itself decides nothing, only what n8n wrote in the table counts. The result goes into the table, never into the answer.
export async function POST(req: Request) {
  const b = await req.json().catch(() => ({})) as { id?: unknown };
  try { await applyReviews(String(b?.id || "").slice(0, 60)); return NextResponse.json({ ok: true }); }
  catch (e) { console.log(`[review] ${e instanceof Error ? e.message : e}`); return NextResponse.json({ ok: false }, { status: 502 }); }
}
