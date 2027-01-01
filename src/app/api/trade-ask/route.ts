import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders, reqHost } from "@/lib/auth";
import { findByColumn, n8nConfig } from "@/lib/n8n";
import { memberBlock } from "@/lib/team";
import { IS_AISHA } from "@/lib/brand";
import { normApp } from "@/lib/trade-apps";
import { askAdmin } from "@/lib/done-check";

export const dynamic = "force-dynamic";

// v8.9: "Ask admin" under a stopped Done. The admin gets a notification and can press Done himself.
export async function POST(req: Request) {
  const s = await getSession(); if (!s) return jsonError("Unauthorized", 401);
  const origin = req.headers.get("origin"); if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  if (IS_AISHA || s.role !== "member") return jsonError("Only for agents", 403);
  const b = await req.json().catch(() => ({})), chatId = String(b.chatId || "").trim(), app = normApp(b.app), why = String(b.why || "").replace(/\s+/g, " ").trim().slice(0, 240);
  if (!/^\d{1,24}$/.test(chatId) || !app) return jsonError("Invalid trade");
  try {
    const row = await findByColumn(n8nConfig().tables.clients, "client_id", chatId); if (!row) return jsonError("User not found", 404);
    const stop = memberBlock(row, s.role, s.name, false); if (stop) return jsonError(stop, 403);
    const sent = await askAdmin({ chatId, app, by: s.name, why, user: `${String(row.first_name || "User")} ${String(row.phone_number || "").slice(-10)}`.trim() });
    return NextResponse.json({ ok: true, sent }, { headers: privateJsonHeaders });
  } catch (e) { return NextResponse.json({ error: "Not sent", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders }); }
}
