import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { requireAdmin, jsonError, privateJsonHeaders, getSession , reqHost } from "@/lib/auth";
import { n8nConfig, findByColumn, upsertByClientId, sendTelegram, sendTelegramPhoto, logAdminMessage, logAdminPhoto, pauseAfterHumanReply } from "@/lib/n8n";
import { getTemplates } from "@/lib/trade-templates";
import { waitUntil } from "@vercel/functions";
import { logTradeEvent } from "@/lib/trade-history";
import { IS_AISHA } from "@/lib/brand";
import { hold, minusLimit, payRates, release, settle, walletOf, type Move } from "@/lib/wallet";
import { raise } from "@/lib/alerts";
import { helpPaid, openHelp } from "@/lib/pay-help";
import { TRADE_APPS_ON, parseTrades, tradesJson, type TradeMap } from "@/lib/trade-apps";

export const dynamic = "force-dynamic";
export const runtime = "nodejs";

// Team app (Aisha and Aarohi): "Payment bheja". Sends the payment screenshot, then the campaign's trade instructions,
// and moves the user to the Payment tab (trade_status = payment_sent). Nothing is marked if the photo fails.
export async function POST(req: Request) {
  const practice = await training(req); if (practice) return practice;
  const session = await getSession();
  if (!session) return jsonError("Unauthorized", 401);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);

  const body = await req.json().catch(() => ({}));
  const chatId = String(body.chatId || "").trim();
  const by = String(body.by || "").replace(/\s+/g, " ").trim().slice(0, 40);
  const base = (await getTemplates()).find(t => t.key === String(body.template || ""));
  // Ashish Team (2 Dec 2026): "✍ Custom message" — the member's own text goes instead of the app's default message.
  const custom = TRADE_APPS_ON ? String(body.text || "").trim() : "";
  if (custom.length > 3500) return jsonError("Message is too long (max 3500 characters)");
  const template = base && custom ? { ...base, message: custom } : base;
  const imageBase64 = String(body.imageBase64 || "").replace(/^data:[^,]*,/, "");
  const mimeType = /^image\/(jpeg|png|webp)$/.test(String(body.mimeType || "")) ? String(body.mimeType) : "image/jpeg";
  if (!/^\d{1,24}$/.test(chatId)) return jsonError("Invalid Telegram chat ID");
  if (!template) return jsonError("Choose an app");
  if (!imageBase64 || !/^[A-Za-z0-9+/=]+$/.test(imageBase64) || imageBase64.length > 4_000_000) return jsonError("Attach the payment screenshot");

  const cfg = n8nConfig();
  const row = await findByColumn(cfg.tables.clients, "client_id", chatId).catch(() => undefined);
  if (!row) return jsonError("User not found", 404);
  const isMember = session.role === "member";
  if (isMember && String(row.trade_status || "") === "done") return jsonError("Trade Done — ye chat band hai", 403);
  // v6.8: a teammate pays for somebody else: the user stays with the one who asked.
  const help = isMember && !IS_AISHA ? await openHelp(chatId, session.name).catch(() => undefined) : undefined;
  const extra = isMember && !String(row.assigned_to || "").trim() ? { assigned_to: help ? help.from : session.name } : {};

  // v6.2: the amount leaves the agent's wallet. v8.1: also when it is empty, the wallet goes below zero.
  let move: Move | null = null;
  if (isMember && !IS_AISHA) {
    try {
      const h = await hold(session.name, template.key, template.name, chatId, String(row.first_name || ""), body.amount);
      if (!h.ok) return jsonError(h.error, 409);
      move = h.move;
    } catch { return jsonError("The wallet could not be checked, try again", 502); }
  }

  let photo: any;
  try { photo = await sendTelegramPhoto(chatId, imageBase64, mimeType, ""); }
  catch (error) { await release(move); return NextResponse.json({ error: "Screenshot not sent", detail: error instanceof Error ? error.message : "" }, { status: 502, headers: privateJsonHeaders }); }
  const bg: Promise<unknown>[] = [logAdminPhoto(chatId, "", String(photo?.file_id || ""), String(photo?.message_id || "")).catch(() => undefined)];

  if (move) bg.push(settle(move));

  let textSent = false, textError = "";
  try {
    const r: any = await sendTelegram(chatId, template.message);
    textSent = true;
    bg.push(logAdminMessage(chatId, template.message, String(r?.result?.message_id || r?.message_id || "")).catch(() => undefined));
  } catch (error) { textError = error instanceof Error ? error.message : "send failed"; }

  const at = new Date().toISOString();
  let saved = false;
  // Ashish Team (2 Dec 2026): remember which app this payment was for (trade_apps map).
  let trades: TradeMap | null = null;
  const appCol: Record<string, string> = {};
  if (TRADE_APPS_ON) { trades = { ...parseTrades(row.trade_apps), [template.key]: "payment_sent" }; appCol.trade_apps = tradesJson(trades); }
  const now = { trade_status: "payment_sent", trade_status_at: at, trade_status_by: by, trade_campaign: template.key, ...extra, ...appCol } as Record<string, string>;
  try {
    await upsertByClientId(cfg.tables.clients, chatId, now);
    saved = true;
  } catch {}
  if (saved) bg.push(logTradeEvent(chatId, String(row.first_name || ""), "payment_sent", template.key, by, at, now));
  if (!IS_AISHA) bg.push(helpPaid(chatId, template.key, session.name).catch(() => undefined));
  let balance: number | undefined;
  if (move) {
    const w = await walletOf(session.name), limit = await minusLimit(), low = Math.max(20, ...Object.values(await payRates()));
    balance = w.balance;
    if (w.balance <= -limit) bg.push(raise(`wallet-minus:${session.name}:${w.lastAdd}:${Math.floor(-w.balance / limit)}`, `${session.name}'s wallet is −₹${-w.balance}`, `It is below your limit of −₹${limit}. Payments go on. Add the money you gave.`).catch(() => undefined));
    else if (w.balance < low) bg.push(raise(`wallet-low:${session.name}:${w.lastAdd}`, `${session.name}'s wallet is ${w.balance < 0 ? "below zero" : "almost empty"}`, `Balance ${w.balance < 0 ? "−" : ""}₹${Math.abs(w.balance)}. Payments go on. Add money to the wallet.`).catch(() => undefined));
  }
  bg.push(pauseAfterHumanReply(chatId).catch(() => undefined));
  waitUntil(Promise.all(bg));
  console.log(`[trade-payment] ${chatId} campaign=${template.key} by "${by}" photo=ok text=${textSent ? "ok" : "FAILED " + textError} saved=${saved}`);
  return NextResponse.json({ ok: true, status: "payment_sent", at, by, campaign: template.key, textSent, textError, saved, ...(move ? { paid: -move.amount, balance } : {}), ...(trades ? { trades } : {}) }, { headers: privateJsonHeaders });
}
