import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { n8nConfig, readRows } from "@/lib/n8n";

// 8 Dec 2026: alerts written by the n8n "Aarohi Watchdog" workflow (table watchdog_alerts). Master login only.
const TABLE = process.env.N8N_WATCHDOG_TABLE_ID || "xlU6rHwmvaJ8LFnt";
const IST = 5.5 * 3600 * 1000;

export async function GET(req: Request) {
  const who = await getSession(); if (!who) return jsonError("Unauthorized", 401);
  // 1 Jan 2027: logged in with another password is not "logged out": the page says so, it used to jump to the login and back without end.
  if (who.role !== "master") return jsonError("This page needs the admin password", 403);
  if (!n8nConfig().configured) return jsonError("n8n API is not configured on the server.", 503);
  const day = new URL(req.url).searchParams.get("day") === "yesterday" ? 1 : 0;
  const istNow = new Date(Date.now() + IST);
  const start = Date.UTC(istNow.getUTCFullYear(), istNow.getUTCMonth(), istNow.getUTCDate()) - IST - day * 86400000;
  const end = start + 86400000;
  try {
    const rows = await readRows(TABLE, {
      sortBy: "id:desc",
      max: 3000,
      filter: { type: "and", filters: [
        { columnName: "createdAt", condition: "gte", value: new Date(start).toISOString() },
        { columnName: "createdAt", condition: "lt", value: new Date(end).toISOString() },
      ] },
    });
    const alerts = rows.filter(r => r.kind === "alert").map(r => ({ id: r.id, at: r.alert_time || r.createdAt, type: r.type || "", chatId: r.chat_id || "", name: r.user_name || "", text: r.text || "" }));
    const runs = rows.filter(r => r.kind === "run");
    const lastRun = runs[0] ? { at: runs[0].alert_time || runs[0].createdAt, issues: Number(runs[0].issues || 0), checked: Number(runs[0].messages_checked || 0) } : null;
    const byType: Record<string, number> = {};
    for (const a of alerts) byType[a.type] = (byType[a.type] || 0) + 1;
    return NextResponse.json({ day: day ? "yesterday" : "today", alerts, byType, runs: runs.length, lastRun, checkedTotal: runs.reduce((s, r) => s + Number(r.messages_checked || 0), 0) }, { headers: privateJsonHeaders });
  } catch (e) {
    return jsonError("Could not read watchdog alerts: " + (e instanceof Error ? e.message.slice(0, 160) : ""), 502);
  }
}
