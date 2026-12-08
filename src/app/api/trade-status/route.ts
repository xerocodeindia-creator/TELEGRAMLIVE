import { NextResponse } from "next/server";
import { requireAdmin, jsonError, privateJsonHeaders, getSession , reqHost } from "@/lib/auth";
import { n8nConfig, upsertByClientId, findByColumn } from "@/lib/n8n";
import { logTradeEvent } from "@/lib/trade-history";
import { waitUntil } from "@vercel/functions";
import { TRADE_APPS_ON, normApp, parseTrades, tradesJson, overall, type TradeMap } from "@/lib/trade-apps";

export const dynamic = "force-dynamic";

// Team app (Aisha and Aarohi): mark a Trade Qualified user as "done" (trade completed) or "not_interested",
// or clear it ("") to put the user back in the Trade Qualified list. Stored on aisha_client_progress.
const ALLOWED = new Set(["done", "not_interested", "payment_sent", ""]);

export async function POST(req: Request) {
  const session = await getSession();
  if (!session) return jsonError("Unauthorized", 401);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const body = await req.json().catch(() => ({}));
  const chatId = String(body.chatId || "").trim();
  const status = String(body.status ?? "").trim();
  const by = String(body.by || "").replace(/\s+/g, " ").trim().slice(0, 40);
  if (!/^\d{1,24}$/.test(chatId)) return jsonError("Invalid Telegram chat ID");
  if (!ALLOWED.has(status)) return jsonError("Invalid status");
  const cfg = n8nConfig();
  const t0 = Date.now();
  try {
    // Only existing users can be marked (upsert must never create a new progress row).
    const row = await findByColumn(cfg.tables.clients, "client_id", chatId);
    if (!row) return jsonError("User nahi mila", 404);
    const isMember = session.role === "member";
    // Ashish Team: a Done user is locked for members (only the master admin can move him back).
    if (isMember && String(row.trade_status || "") === "done") return jsonError("Trade Done — sirf admin badal sakta hai", 403);
    const extra: Record<string, string> = isMember && status && !String(row.assigned_to || "").trim() ? { assigned_to: session.name } : {};
    // Ashish Team (2 Dec 2026): which app the step is for (Done: choice / angel / hdfc / others).
    // Done for one app while another app is still open keeps the user open (overall status from trade_apps).
    let finalStatus = status, campaign = status ? String(row.trade_campaign || "") : "", trades: TradeMap | null = null;
    const app = TRADE_APPS_ON ? normApp(body.app) : "";
    if (TRADE_APPS_ON) {
      const m = parseTrades(row.trade_apps);
      if (status === "done") {
        if (app) m[app] = "done"; else for (const k of Object.keys(m)) m[k] = "done"; // old APK: Done = everything done
        const o = overall(m, app || campaign);
        finalStatus = o.status; campaign = o.campaign;
      } else if (status === "") {
        if (app) m[app] = "pending"; else for (const k of Object.keys(m)) m[k] = "pending";
      }
      trades = m;
      extra.trade_apps = tradesJson(m);
      if (status === "done") extra.trade_campaign = campaign; else if (status === "") extra.trade_campaign = "";
    }
    const at = finalStatus || status === "done" ? new Date().toISOString() : "";
    await upsertByClientId(cfg.tables.clients, chatId, { trade_status: finalStatus, trade_status_at: at, trade_status_by: finalStatus || status ? by : "", ...extra });
    // 27 Nov 2026: history row is written after the response (the app waited for it).
    waitUntil(logTradeEvent(chatId, String(row.first_name || ""), status || "back_to_tq", status ? (app || campaign) : app, by, at || new Date().toISOString()));
    console.log(`[trade-status] ${chatId} -> "${status}"${app ? " app=" + app : ""} final="${finalStatus}" by "${by}" ${Date.now() - t0} ms`);
    return NextResponse.json({ ok: true, chatId, status: finalStatus, at, by: finalStatus || status ? by : "", campaign, ...(trades ? { trades } : {}) }, { headers: privateJsonHeaders });
  } catch (error) {
    console.log(`[trade-status] ERROR ${chatId}: ${error instanceof Error ? error.message : String(error)}`);
    return NextResponse.json({ error: "Save nahi hua", detail: error instanceof Error ? error.message : "" }, { status: 502, headers: privateJsonHeaders });
  }
}
