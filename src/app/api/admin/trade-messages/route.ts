import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { upsertByClientId } from "@/lib/n8n";
import { TRADE_TEMPLATES, TRADE_MESSAGES_TABLE, getTemplates, forgetSavedMessages } from "@/lib/trade-templates";

export const dynamic = "force-dynamic";

// Ashish Team (2 Dec 2026), master admin only: the message that goes after the payment screenshot, per app.
// GET → { templates }   POST { app: "choice"|"angel"|"hdfc"|"others", message } → saved (empty = back to default)
export async function GET() {
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  return NextResponse.json({ templates: await getTemplates() }, { headers: privateJsonHeaders });
}

export async function POST(req: Request) {
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  if (IS_AISHA) return jsonError("Not available", 404);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host !== new URL(req.url).host) return jsonError("Cross-origin request denied", 403);
  const b = await req.json().catch(() => ({}));
  const app = String(b.app || "");
  const message = String(b.message ?? "").trim();
  if (!TRADE_TEMPLATES.some(t => t.key === app)) return jsonError("Choose an app");
  if (message.length > 3500) return jsonError("Message is too long (max 3500 characters)");
  try {
    await upsertByClientId(TRADE_MESSAGES_TABLE, app, { message, updated_by: s.name || "Admin" });
    forgetSavedMessages();
    console.log(`[trade-messages] ${app} saved by ${s.name} (${message.length} chars)`);
    return NextResponse.json({ ok: true, templates: await getTemplates() }, { headers: privateJsonHeaders });
  } catch (e) {
    return NextResponse.json({ error: "Not saved", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders });
  }
}
