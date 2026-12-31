import { readReportToken } from "@/lib/report-token";
import { BOT_NAME, IS_AISHA, TEAM_APPS } from "@/lib/brand";
import { adminView } from "@/lib/admin-view";
import { boardWorkbook } from "@/lib/board";
import { callsWorkbook, earningsWorkbook, payoutsWorkbook, walletWorkbook, movesWorkbook } from "@/lib/money-xlsx";
import { sameName } from "@/lib/auth";
import { computeRevenue, countByDay, loadSettings } from "@/lib/revenue";
import { listWorkbook, memberWorkbook, revenueWorkbook, teamWorkbook, TRADE_FILES, tradesWorkbook } from "@/lib/report-xlsx";
import { rangeFor, loadData, accounts, trades, leads, istDay } from "@/lib/admin-data";

// Name on the report file. 23 Dec 2026: Aarohi shows as XeroCode; the Aisha dashboard output is left as it was.
const REPORT_NAME = IS_AISHA ? "Aarohi" : BOT_NAME;

export const dynamic = "force-dynamic";

// Excel (CSV, opens in Excel / Google Sheets) report for the Ashish Team master admin. Link from /api/admin/report-link (10 min).
const IST = 5.5 * 3600 * 1000;
const hm = (t: number) => new Date(t + IST).toISOString().slice(11, 16);
const cell = (v: unknown) => { const s = String(v ?? ""); return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s; };
const EVENT: Record<string, string> = { payment_sent: "Funds / payment bheja", done: "Trade done", not_interested: "Not interested", back_to_tq: "Wapas list mein" };

export async function GET(req: Request) {
  const tok = readReportToken(new URL(req.url).searchParams.get("t") || "");
  if (!tok) return new Response("The link has expired. Tap Excel in the app again.", { status: 403 });
  if (tok.kind === "board" && !IS_AISHA) {
    try {
      const b = await boardWorkbook(tok.range === "7d" || tok.range === "month" ? tok.range : "today");
      return new Response(new Uint8Array(b.file), { headers: { "Content-Type": "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Cache-Control": "no-store", "Content-Disposition": `attachment; filename="Leaderboard_${b.from}${b.from === b.to ? "" : "_to_" + b.to}.xlsx"` } });
    } catch (e) { console.log("[report] " + (e instanceof Error ? e.message : e)); return new Response("The report could not be made. Please try again from the app.", { status: 502 }); }
  }
  const r = rangeFor(tok.range, tok.from, tok.to);
  if ((tok.kind === "wallet" || tok.kind === "earnings" || tok.kind === "payouts" || tok.kind === "calls" || tok.kind === "moves") && !IS_AISHA) { // v8.1: needs none of the clients
    try {
      const b = tok.kind === "moves" ? await movesWorkbook(r) : tok.kind === "wallet" ? await walletWorkbook(r, tok.member || "") : tok.kind === "payouts" ? await payoutsWorkbook(r, tok.member || "") : tok.kind === "calls" ? await callsWorkbook(r, tok.member || "") : await earningsWorkbook(r, tok.member || "");
      return new Response(new Uint8Array(b), { headers: { "Content-Type": "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Cache-Control": "no-store", "Content-Disposition": `attachment; filename="${(tok.member || "Team").replace(/[^A-Za-z0-9_-]+/g, "_")}_${tok.kind}_${r.from}${r.from === r.to ? "" : "_to_" + r.to}.xlsx"` } });
    } catch (e) { console.log("[report] " + (e instanceof Error ? e.message : e)); return new Response("The report could not be made. Please try again from the app.", { status: 502 }); }
  }
  const data = await loadData(r), { clients, history } = data;
  // Ashish Team v4.0 (25 Dec 2026): real Excel files with Angel and Choice on their own sheets. Team Dhruv keeps the CSV below.
  if (!IS_AISHA) {
    try {
      const file = (b: Buffer, name: string) => new Response(new Uint8Array(b), { headers: { "Content-Type": "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Cache-Control": "no-store",
        "Content-Disposition": `attachment; filename="${name.replace(/[^A-Za-z0-9_-]+/g, "_")}_${r.from}${r.from === r.to ? "" : "_to_" + r.to}.xlsx"` } });
      if (tok.kind === "revenue") { const set = await loadSettings(r); return file(revenueWorkbook(r, computeRevenue(r, countByDay(clients, r), set.rates, set.fixes)), "Revenue"); }
      const { body, lists } = await adminView(r);
      if (tok.key?.startsWith("trades:")) { // v8.0: the Excel page
        const what = tok.key.slice(7), one = tok.member ? body.members.find(x => sameName(x.name, tok.member!)) : undefined;
        if (!TRADE_FILES.includes(what) || (tok.member && !one)) return new Response("List not found", { status: 404 });
        return file(await tradesWorkbook(what, r, lists, one ? [one.name] : body.members.map(x => x.name), one?.name || ""), `${one?.name || "Everyone"}_${{ angel: "Angel", choice: "Choice", split: "Angel_and_Choice", all: "All_trades" }[what]}`);
      }
      // v5.0: the file holds exactly the list it was asked from ("accounts", "app:Upstox", "member:Rahul:done:angel" …).
      if (tok.key) return tok.key in lists ? file(await listWorkbook(tok.title || tok.key, tok.key, r, lists[tok.key]), tok.title || "List") : new Response("List not found", { status: 404 });
      if (tok.member) {
        const m = body.members.find(x => sameName(x.name, tok.member!));
        return m ? file(await memberWorkbook(m.name, r, lists), m.name + "_trades") : new Response("Member not found", { status: 404 });
      }
      return file(await teamWorkbook(r, lists, body.members as any), "Team_trades");
    } catch (e) {
      console.log("[report] " + (e instanceof Error ? e.message : e));
      return new Response("The report could not be made. Please try again from the app.", { status: 502 });
    }
  }
  const acc = accounts(clients, r), tr = trades(history, r);
  const lines: unknown[][] = [];
  lines.push([`${REPORT_NAME} report — ${r.label} (${r.from} se ${r.to})`]);
  lines.push([]);
  lines.push(["Naye leads", leads(clients, r)]);
  lines.push(["Accounts total", acc.length]);
  for (const app of [...new Set([...TEAM_APPS.map(([, x]) => x), ...acc.map(a => a.app)])]) lines.push([`  ${app}`, acc.filter(a => a.app === app).length]);
  for (let i = 1; i <= 3; i++) lines.push([`  Task ${i}`, acc.filter(a => Math.min(3, a.taskNo) === i).length]);
  lines.push(["Funds / payment bheja", tr.filter(x => x.event === "payment_sent").length]);
  lines.push(["Trade done", tr.filter(x => x.event === "done").length]);
  lines.push(["Not interested", tr.filter(x => x.event === "not_interested").length]);
  lines.push([]);
  lines.push(["Team member", "Funds bheja", "Trade done", "Not interested"]);
  const by = [...new Set(tr.map(x => x.by).filter(Boolean))].sort();
  for (const b of by) lines.push([b, ...["payment_sent", "done", "not_interested"].map(e => tr.filter(x => x.by === b && x.event === e).length)]);
  lines.push([]);
  lines.push(["ACCOUNTS"]);
  lines.push(["Date", "Time", "Naam", "Telegram ID", "Number", "App", "Task no.", "Team member"]);
  for (const a of acc) lines.push([istDay(a.t), hm(a.t), a.name, a.id, a.phone, a.app, a.taskNo, a.assigned]);
  lines.push([]);
  lines.push(["TRADE / FUNDS"]);
  lines.push(["Date", "Time", "Naam", "Telegram ID", "Kya hua", "Kisne kiya", "Campaign"]);
  for (const x of tr) lines.push([istDay(x.t), hm(x.t), x.name, x.id, EVENT[x.event] || x.event, x.by, x.campaign]);
  const csv = "﻿" + lines.map(l => l.map(cell).join(",")).join("\r\n");
  return new Response(csv, { headers: { "Content-Type": "text/csv; charset=utf-8", "Content-Disposition": `attachment; filename="${REPORT_NAME}_Report_${r.from}_to_${r.to}.csv"`, "Cache-Control": "no-store" } });
}
