import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { requireAdmin, jsonError, privateJsonHeaders, getSession , reqHost } from "@/lib/auth";
import { n8nConfig, upsertByClientId, findByColumn } from "@/lib/n8n";
import { appsDone, logTradeEvent } from "@/lib/trade-history";
import { earnDone, rejectedAt } from "@/lib/earn";
import { IS_AISHA } from "@/lib/brand";
import { CHECKED, askedBy, checkDone } from "@/lib/done-check";
import { waitUntil } from "@vercel/functions";
import { TRADE_APPS_ON, accountsIn, normApp, parseTrades, tradesJson, overall, withAccounts, type TradeMap } from "@/lib/trade-apps";

export const dynamic = "force-dynamic";

// Team app (Aisha and Aarohi): mark a Trade Qualified user as "done" (trade completed) or "not_interested",
// or clear it ("") to put the user back in the Trade Qualified list. Stored on aisha_client_progress.
const ALLOWED = new Set(["done", "not_interested", "payment_sent", ""]);

export async function POST(req: Request) {
  const practice = await training(req); if (practice) return practice;
  const session = await getSession();
  if (!session) return jsonError("Unauthorized", 401);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const body = await req.json().catch(() => ({}));
  const chatId = String(body.chatId || "").trim();
  const status = String(body.status ?? "").trim();
  let by = String(body.by || "").replace(/\s+/g, " ").trim().slice(0, 40);
  if (!/^\d{1,24}$/.test(chatId)) return jsonError("Invalid Telegram chat ID");
  if (!ALLOWED.has(status)) return jsonError("Invalid status");
  const cfg = n8nConfig();
  const t0 = Date.now();
  try {
    // Only existing users can be marked (upsert must never create a new progress row).
    const row = await findByColumn(cfg.tables.clients, "client_id", chatId);
    if (!row) return jsonError("User not found", 404);
    const isMember = session.role === "member";
    // Ashish Team: a Done user is locked for members (only the master admin can move him back).
    if (isMember && String(row.trade_status || "") === "done") return jsonError("Trade Done — sirf admin badal sakta hai", 403);
    const extra: Record<string, string> = isMember && status && !String(row.assigned_to || "").trim() ? { assigned_to: session.name } : {};
    // Ashish Team (2 Dec 2026): which app the step is for (Done: choice / angel / hdfc / others).
    // Done for one app while another app is still open keeps the user open (overall status from trade_apps).
    let finalStatus = status, campaign = status ? String(row.trade_campaign || "") : "", trades: TradeMap | null = null, before: TradeMap = {};
    const app = TRADE_APPS_ON ? normApp(body.app) : "";
    // v8.9 (1 Jan 2027, the admin): Done in Angel or Choice only with a finished order of that same app in the chat. The admin himself is never stopped.
    let asker = "";
    if (!IS_AISHA && status === "done") {
      if (isMember && !app) return jsonError("Choose the app of the trade");
      if (isMember && CHECKED.includes(app) && parseTrades(row.trade_apps)[app] !== "done") {
        const block = await checkDone(chatId, app, await rejectedAt(chatId, app).catch(() => 0));
        if (block) return NextResponse.json({ error: `${block.title}. ${block.why}`, block }, { status: 409, headers: privateJsonHeaders });
      }
      if (app) asker = await askedBy(chatId, app).catch(() => "");
      if (asker && !isMember) by = asker; else asker = "";
    }
    if (TRADE_APPS_ON) {
      let m = parseTrades(row.trade_apps);
      // v8.3 (31 Dec 2026): an account in the other app (Choice / Angel) without a tag: it is still open, the user stays in Activate.
      if (!IS_AISHA && status === "done" && app && accountsIn(row.completed_tasks).some(a => a !== app && !m[a])) m = withAccounts(m, row.completed_tasks, await appsDone(chatId));
      before = { ...m };
      if (status === "done") {
        if (app) m[app] = "done"; else for (const k of Object.keys(m)) m[k] = "done"; // old APK: Done = everything done
        const o = overall(m, app || campaign);
        finalStatus = o.status; campaign = o.campaign;
      } else if (status === "") {
        // 1 Jan 2027, the admin: back in Activate opens only what is still open. An app whose trade is Done stays Done, whoever brings him back.
        if (app) m[app] = "pending"; else if (IS_AISHA) for (const k of Object.keys(m)) m[k] = "pending";
        else { m = withAccounts(m, row.completed_tasks, await appsDone(chatId)); for (const k of Object.keys(m)) if (m[k] !== "done") m[k] = "pending"; }
      }
      trades = m;
      extra.trade_apps = tradesJson(m);
      if (status === "done") extra.trade_campaign = campaign; else if (status === "") extra.trade_campaign = "";
    }
    const at = finalStatus || status === "done" ? new Date().toISOString() : "";
    const now = { trade_status: finalStatus, trade_status_at: at, trade_status_by: finalStatus || status ? by : "", ...extra };
    await upsertByClientId(cfg.tables.clients, chatId, now);
    // 27 Nov 2026: history row is written after the response (the app waited for it).
    waitUntil(logTradeEvent(chatId, String(row.first_name || ""), status || "back_to_tq", status ? (app || campaign) : app, by, at || new Date().toISOString(), now));
    // v6.8 (Aarohi): the agent's pay for each app that became Done now. 1 Jan 2027: nothing is ever taken back, and one user pays once per app.
    if (!IS_AISHA && trades) {
      const name = String(row.first_name || ""), done = Object.keys(trades).filter(k => trades![k] === "done" && before[k] !== "done");
      const apps = done.length ? done : status === "done" && !Object.keys(before).length ? [campaign || "others"] : [];
      if (status === "done" && (isMember || asker)) waitUntil(earnDone(chatId, name, apps, asker || session.name).catch(() => undefined));
    }
    console.log(`[trade-status] ${chatId} -> "${status}"${app ? " app=" + app : ""} final="${finalStatus}" by "${by}" ${Date.now() - t0} ms`);
    return NextResponse.json({ ok: true, chatId, status: finalStatus, at, by: finalStatus || status ? by : "", campaign, ...(trades ? { trades } : {}) }, { headers: privateJsonHeaders });
  } catch (error) {
    console.log(`[trade-status] ERROR ${chatId}: ${error instanceof Error ? error.message : String(error)}`);
    return NextResponse.json({ error: "Not saved", detail: error instanceof Error ? error.message : "" }, { status: 502, headers: privateJsonHeaders });
  }
}
