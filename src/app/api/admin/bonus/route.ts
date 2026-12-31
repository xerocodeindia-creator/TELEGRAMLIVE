import { NextResponse } from "next/server";
import { waitUntil } from "@vercel/functions";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { IS_AISHA, TEAM_ADMIN_CHAT } from "@/lib/brand";
import { n8nConfig, sendTelegram, readRows, logAdminMessage, upsertByClientId, findByColumn, type Row } from "@/lib/n8n";
import { appsDone } from "@/lib/trade-history";
import { TRADE_APPS_ON, APP_NAME, accountsIn, normApp, parseTrades, tradesJson, withAccounts, withPending } from "@/lib/trade-apps";

export const dynamic = "force-dynamic";
export const maxDuration = 300;

// Team app master admin (Ashish Team 28 Nov 2026, Team Dhruv too): Bonus Ready campaign from the app.
// Uses the existing n8n "Bonus Campaign Webhook" (same rules as the chat-run campaign: already-sent users are skipped).
//  { numbers: "pasted text", mode: "step1"|"followup", step: "dry"|"test"|"send" }
// dry  → who will get it / not found / skipped (nothing sent)
// test → the message only to the admin's own Telegram
// send → real send runs in the background; the summary comes on the admin's Telegram.
const ADMIN_CHAT = TEAM_ADMIN_CHAT;
// Aisha's webhook (28 Nov 2026) answers in its own shape: would_send / unmatched_count / skipped_* id lists / message,
// and has no testAdmin. The app gets the same shape from both bots.
const fromAishaDry = (j: any, parsed: number) => ({
  parsed, willSend: j.would_send ?? 0, notFound: [], notFoundCount: j.unmatched_count ?? 0,
  skipped: [
    ...(j.skipped_already_bonus || []).map((id: string) => ({ name: "ID " + id, last4: "", why: "already in campaign" })),
    ...(j.skipped_trade_status || []).map((id: string) => ({ name: "ID " + id, last4: "", why: "trade status set" })),
  ],
  list: (j.list || []).map((x: any) => ({ name: x.name, last4: x.phone_last4 })),
});

function parseNumbers(text: string) {
  // Numbers may be one per line, comma/space separated, with +91 / 91 / 0, or written as "98765 43210".
  const out: string[] = [];
  const push = (d: string) => {
    const p = d.length === 12 && d.startsWith("91") ? d.slice(2) : d.length === 11 && d.startsWith("0") ? d.slice(1) : d;
    if (/^[6-9]\d{9}$/.test(p) && !out.includes(p)) out.push(p);
  };
  for (const line of String(text || "").split(/[\n,;|]+/)) {
    let buf = "";
    for (const g of line.match(/\d+/g) || []) {
      if (g.length >= 10) { if (buf) push(buf); buf = ""; push(g); continue; }
      buf += g;
      const need = buf.startsWith("91") ? 12 : buf.startsWith("0") ? 11 : 10; // "+91 98765 43210" → wait for all 12 digits
      if (buf.length >= need) { push(buf); buf = ""; }
    }
    if (buf) push(buf);
  }
  return out;
}

async function callCampaign(body: object) {
  const { baseUrl } = n8nConfig();
  const path = process.env.AAROHI_BONUS_WEBHOOK_PATH || "";
  if (!baseUrl || !path) throw new Error("Bonus webhook is not set on the server");
  const r = await fetch(`${baseUrl}/webhook/${path}`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body), cache: "no-store" });
  const t = await r.text();
  let j: any = {};
  try { j = JSON.parse(t); } catch { j = { raw: t.slice(0, 300) }; }
  if (!r.ok) throw new Error(j?.message || `n8n ${r.status}`);
  return Array.isArray(j) ? j[0] || {} : j;
}

// Ashish Team (1 Dec 2026): "Custom message" — the admin writes his own text and it goes to the pasted numbers
// (no bonus rules, nobody skipped except numbers not found in the bot). Same steps: dry → test → send.
async function clientsByPhones(phones: string[]): Promise<Map<string, Row>> {
  const { tables } = n8nConfig();
  const out = new Map<string, Row>();
  for (let i = 0; i < phones.length; i += 40) {
    const part = phones.slice(i, i + 40);
    const rows = await readRows(tables.clients, { filter: { type: "or", filters: part.map(p => ({ columnName: "phone_number", condition: "like", value: "%" + p })) }, max: 2000 });
    for (const r of rows) {
      const p = String(r.phone_number || "").replace(/\D/g, "").slice(-10);
      if (part.includes(p) && /^\d+$/.test(String(r.client_id || "")) && !out.has(p)) out.set(p, r);
    }
  }
  return out;
}

// Ashish Team (2 Dec 2026): the admin says which app the trade is for (Choice / Angel / HDFC / Others).
// Users who really got the message get that app as "pending" (tag on the list row). A user whose earlier
// trade was Done comes back to Activate, because a new app trade is now open for him.
async function tagUsers(ids: string[], app: string, by: string) {
  if (!TRADE_APPS_ON || !app || !ids.length) return 0;
  const { tables } = n8nConfig();
  let n = 0;
  for (let i = 0; i < ids.length; i += 5) {
    await Promise.all(ids.slice(i, i + 5).map(async id => {
      try {
        const row = await findByColumn(tables.clients, "client_id", id);
        if (!row) return;
        const before = parseTrades(row.trade_apps);
        let after = withPending(before, app);
        if (after === before) return;
        // v8.3: his other account shows on the list too.
        if (!IS_AISHA && accountsIn(row.completed_tasks).some(a => !after[a])) after = withAccounts(after, row.completed_tasks, await appsDone(id));
        const reopen = String(row.trade_status || "") === "done" ? { trade_status: "", trade_status_at: new Date().toISOString(), trade_status_by: by, trade_campaign: app } : {};
        await upsertByClientId(tables.clients, id, { trade_apps: tradesJson(after), ...reopen });
        n++;
      } catch (e) { console.log(`[admin-bonus] tag ${id} ${app} failed: ${e instanceof Error ? e.message : e}`); }
    }));
  }
  return n;
}

async function customStep(step: string, phones: string[], text: string, by: string, app = "") {
  if (!text.trim()) throw new Error("Write the message first");
  if (text.length > 3500) throw new Error("Message is too long (max 3500 characters)");
  if (step === "test") { await sendTelegram(ADMIN_CHAT, text); return NextResponse.json({ ok: true, sent: 1 }, { headers: privateJsonHeaders }); }
  const found = await clientsByPhones(phones);
  const list = phones.filter(p => found.has(p)).map(p => { const r = found.get(p)!; return { id: String(r.client_id), name: String(r.first_name || ""), last4: p.slice(-4) }; });
  const notFound = phones.filter(p => !found.has(p));
  if (step === "dry") return NextResponse.json({ parsed: phones.length, willSend: list.length, notFound, skipped: [], list: list.map(x => ({ name: x.name, last4: x.last4 })) }, { headers: privateJsonHeaders });
  const t0 = Date.now();
  waitUntil((async () => {
    let sent = 0; const failed: string[] = []; const sentIds: string[] = [];
    for (let i = 0; i < list.length; i += 5) {
      await Promise.all(list.slice(i, i + 5).map(async u => {
        try {
          const r: any = await sendTelegram(u.id, text);
          sent++; sentIds.push(u.id);
          await logAdminMessage(u.id, text, String(r?.message_id || r?.result?.message_id || ""), "manual_admin", "custom_message").catch(() => undefined);
        } catch { failed.push(u.name + " .." + u.last4); }
      }));
    }
    const tagged = await tagUsers(sentIds, app, by);
    const msg = `✅ Custom message from the app — ${by}${app ? " (" + APP_NAME[app] + " trade)" : ""}\nNumbers: ${phones.length}\nSent: ${sent}\nFailed: ${failed.length}${app ? "\nTagged " + APP_NAME[app] + ": " + tagged : ""}${failed.length ? "\nFailed: " + failed.slice(0, 15).join(", ") : ""}${notFound.length ? "\nNot in bot: " + notFound.length : ""}\nTime: ${Math.round((Date.now() - t0) / 1000)} sec`;
    console.log(`[admin-bonus] custom sent=${sent} failed=${failed.length} ${Date.now() - t0} ms`);
    await sendTelegram(ADMIN_CHAT, msg).catch(() => undefined);
  })());
  return NextResponse.json({ started: true, numbers: list.length }, { headers: privateJsonHeaders });
}

export async function POST(req: Request) {
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  const b = await req.json().catch(() => ({}));
  const phones = parseNumbers(String(b.numbers || ""));
  const app = TRADE_APPS_ON ? normApp(b.app) : "";
  // Aarohi (2 Dec 2026) + Team Dhruv v2.4 (6 Dec 2026, Aisha n8n "angel" mode): Bonus Ready + Angel app = the Angel bonus message only ("angel" mode in n8n):
  // the bot stays quiet after the user's reply (team handles), no hourly reminder.
  const mode = b.mode === "followup" ? "followup" : b.mode === "custom" ? "custom" : (app === "angel" ? "angel" : "step1");
  // "resend": also send to users who already got this campaign (Ashish Team + Team Dhruv, 1 Dec 2026).
  // Aisha's "Bonus Campaign - Split" already reads body.resend (step1 only; follow-up never skips bonus users).
  const resend = b.resend === true;
  const step = ["dry", "test", "send"].includes(b.step) ? b.step : "dry";
  if (step !== "test" && !phones.length) return jsonError("No valid 10-digit number found");
  if (phones.length > 1000) return jsonError("Up to 1000 numbers at a time");
  const t0 = Date.now();
  try {
    if (mode === "custom") return await customStep(step, phones, String(b.text || ""), s.name || "Admin", app);
    if (step === "dry") {
      const j = await callCampaign({ phones, mode, dryRun: true, resend });
      console.log(`[admin-bonus] dry ${mode} in=${phones.length} send=${j.will_send ?? j.would_send} ${Date.now() - t0} ms`);
      if (IS_AISHA) return NextResponse.json(fromAishaDry(j, phones.length), { headers: privateJsonHeaders });
      return NextResponse.json({
        parsed: phones.length, willSend: j.will_send ?? 0, notFound: j.not_found || [], skipped: (j.skipped || []).map((x: any) => ({ name: x.first_name, last4: x.phone_last4, why: x.why })),
        list: (j.list || []).map((x: any) => ({ name: x.first_name, last4: x.phone_last4 })),
      }, { headers: privateJsonHeaders });
    }
    if (step === "test") {
      if (IS_AISHA) {
        // Aisha: take the exact campaign text from a dry run (writes nothing) and send it only to the admin.
        const d = await callCampaign({ phones: [], chatIds: [], mode, dryRun: true });
        const text = String(d.message || "").replace(/&amp;/g, "&");
        if (!text) throw new Error("Message text not found");
        await sendTelegram(ADMIN_CHAT, text);
        return NextResponse.json({ ok: true, sent: 1 }, { headers: privateJsonHeaders });
      }
      const j = await callCampaign({ phones: [], chatIds: [ADMIN_CHAT], mode, dryRun: false, testAdmin: true });
      return NextResponse.json({ ok: (j.sent_count ?? 0) > 0, sent: j.sent_count ?? 0 }, { headers: privateJsonHeaders });
    }
    // Real send: keep going after the app gets its answer; report on the admin's Telegram.
    const by = s.name || "Admin";
    waitUntil((async () => {
      let msg: string;
      try {
        // Who will really get it (same rules) — needed only to put the app tag on those users afterwards.
        const plan = app ? await callCampaign({ phones, mode, dryRun: true, resend }).catch(() => null) : null;
        const j = await callCampaign({ phones, mode, dryRun: false, resend });
        const failedIds = new Set(((j.failed || []) as any[]).map(f => String(f.client_id || f.chatId || "")));
        const tagged = plan ? await tagUsers(((plan.list || []) as any[]).map(x => String(x.client_id || x.chatId || "")).filter(id => /^\d+$/.test(id) && !failedIds.has(id)), app, by) : 0;
        msg = `✅ Bonus campaign (${mode === "followup" ? "follow-up" : "Bonus Ready"}) from the app — ${by}${resend ? " (incl. already sent)" : ""}${app ? " · " + APP_NAME[app] + " trade" : ""}\nNumbers: ${phones.length}\nSent: ${j.sent_count ?? 0}\nFail: ${j.failed_count ?? 0}${app ? "\nTagged " + APP_NAME[app] + ": " + tagged : ""}${(j.failed || []).length ? "\nFail IDs: " + (j.failed as any[]).slice(0, 15).map(f => f.client_id || f.chatId).join(", ") : ""}\nTime: ${Math.round((Date.now() - t0) / 1000)} sec`;
        console.log(`[admin-bonus] send ${mode} in=${phones.length} sent=${j.sent_count} failed=${j.failed_count} ${Date.now() - t0} ms`);
      } catch (e) {
        msg = `⚠️ Bonus campaign from the app failed (${by}): ${e instanceof Error ? e.message : "error"}`;
        console.log(`[admin-bonus] send error ${msg}`);
      }
      await sendTelegram(ADMIN_CHAT, msg).catch(() => undefined);
    })());
    return NextResponse.json({ started: true, numbers: phones.length }, { headers: privateJsonHeaders });
  } catch (e) {
    return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders });
  }
}
