import type { Row } from "@/lib/n8n";
import { sameName } from "@/lib/auth";
import { TEAM_APPS, IS_AISHA } from "@/lib/brand";
import { toMillis } from "@/lib/mappers";
import { rangeFor, accounts, trades, inRange, type Range } from "@/lib/admin-data";
import type { Member } from "@/lib/team";

// Ashish Team master admin numbers (1 Dec 2026). Every number follows the chosen date filter, and every number
// has a list behind it (/api/admin/list?key=…) so the admin can tap it and see exactly those people + phone numbers.
export type ListRow = { id: string; name: string; phone: string; info: string; t: number; status?: string; statusBy?: string; statusAt?: string };
type Data = { clients: Row[]; history: Row[]; bonusSent: Map<string, number> };

const phoneOf = (c?: Row) => String(c?.phone_number || "").replace(/\D/g, "").replace(/^91(?=\d{10}$)/, "");
const EVENT_NAME: Record<string, string> = { payment_sent: "Funds sent", done: "Trade done", not_interested: "Not interested" };

export function buildAdmin(d: Data, r: Range, members: Member[]) {
  const byId = new Map<string, Row>();
  for (const c of d.clients) byId.set(String(c.client_id || ""), c);
  const lists: Record<string, ListRow[]> = {};
  const put = (k: string, rows: ListRow[]) => { lists[k] = rows; return rows.length; };

  // Leads + accounts.
  const leadRows = d.clients.filter(c => /^\d+$/.test(String(c.client_id || "")) && inRange(toMillis(c.createdAt), r))
    .map(c => ({ id: String(c.client_id), name: String(c.first_name || ""), phone: phoneOf(c), info: "Joined", t: toMillis(c.createdAt) }));
  const acc = accounts(d.clients, r);
  const accRow = (a: (typeof acc)[number]) => ({ id: a.id, name: a.name, phone: a.phone, info: `${a.app} · Task ${a.taskNo}`, t: a.t });
  put("leads", leadRows);
  put("accounts", acc.map(accRow));
  const apps = [...TEAM_APPS.map(([, a]) => a), ...[...new Set(acc.map(a => a.app))].filter(a => !TEAM_APPS.some(([, x]) => x === a))];
  const byApp: Record<string, number> = {};
  for (const app of apps) byApp[app] = put("app:" + app, acc.filter(a => a.app === app).map(accRow));
  const byTask = [1, 2, 3].map(n => put("task:" + n, acc.filter(a => Math.min(3, a.taskNo) === n).map(accRow)));

  // Trade / funds: one row per user and event (the last time it happened in the range).
  const tr = trades(d.history, r);
  // Both apps (Team Dhruv too since 1 Dec 2026): each user counts once per event.
  const lastEvent = (ev: string, who?: string) => {
    const m = new Map<string, (typeof tr)[number]>();
    // Ashish Team (2 Dec 2026): a user can have a trade in more than one app — count once per user AND app.
    tr.forEach(x => { if (x.event === ev && (!who || sameName(x.by, who))) m.set(IS_AISHA ? x.id : x.id + "|" + (x.campaign || ""), x); });
    return [...m.values()].sort((a, b) => a.t - b.t).map(x => ({ id: x.id, name: x.name || String(byId.get(x.id)?.first_name || ""), phone: phoneOf(byId.get(x.id)), info: `${EVENT_NAME[x.event] || x.event}${x.by ? " · " + x.by : ""}${x.campaign ? " · " + x.campaign : ""}`, t: x.t }));
  };
  const trade = { payment: put("payment", lastEvent("payment_sent")), done: put("done", lastEvent("done")), notInt: put("notInt", lastEvent("not_interested")) };

  // Bonus users: counted on the day their Bonus Ready message went out.
  const status = (c: Row) => String(c.trade_status || "");
  const bonusAll = d.clients.filter(c => String(c.bonus_status || "") && /^\d+$/.test(String(c.client_id || "")));
  // Team Dhruv too (1 Dec 2026): Aisha logs the send in aisha_conversation_messages (event_key …_out_bonus_step1_…).
  const bonusIn = bonusAll.filter(c => inRange(d.bonusSent.get(String(c.client_id)) || 0, r));
  const bRow = (c: Row) => ({ id: String(c.client_id), name: String(c.first_name || ""), phone: phoneOf(c),
    info: [c.bonus_status === "step2" ? "Replied" : "No reply", status(c) ? EVENT_NAME[status(c)] || status(c) : "Open", String(c.assigned_to || "") ? "👤 " + c.assigned_to : ""].filter(Boolean).join(" · "),
    t: d.bonusSent.get(String(c.client_id)) || 0 });
  const open = bonusIn.filter(c => !["done", "not_interested"].includes(status(c)));
  const bonus = {
    total: put("bonus:sent", bonusIn.map(bRow)),
    replied: put("bonus:replied", bonusIn.filter(c => c.bonus_status === "step2").map(bRow)),
    noReply: put("bonus:noReply", bonusIn.filter(c => c.bonus_status === "step1").map(bRow)),
    active: put("bonus:open", open.map(bRow)),
    unassigned: put("bonus:unassigned", open.filter(c => !String(c.assigned_to || "").trim()).map(bRow)),
  };

  // Team members (same date filter). "Open users" = bonus users of this range given to the member and not finished.
  const names = new Map<string, string>();
  for (const m of members) names.set(m.name.toLowerCase(), m.name);
  for (const c of d.clients) { const a = String(c.assigned_to || "").trim(); if (a && !names.has(a.toLowerCase())) names.set(a.toLowerCase(), a); }
  for (const x of tr) if (x.by && !names.has(x.by.toLowerCase())) names.set(x.by.toLowerCase(), x.by);
  const today = rangeFor("today");
  const todayTr = trades(d.history, today);
  const perMember = [...names.values()].sort((a, b) => a.localeCompare(b)).map(n => {
    const k = (f: string) => `member:${n}:${f}`;
    const todayList = todayTr.filter(x => x.event === "done" && sameName(x.by, n));
    const todayDone = new Set(todayList.map(x => x.id)).size;
    return {
      name: n,
      assigned: put(k("assigned"), open.filter(c => sameName(String(c.assigned_to || ""), n)).map(bRow)),
      payment: put(k("payment"), lastEvent("payment_sent", n)),
      done: put(k("done"), lastEvent("done", n)),
      notInt: put(k("notInt"), lastEvent("not_interested", n)),
      target: members.find(m => sameName(m.name, n))?.target || 0,
      todayDone,
      lastLogin: members.find(m => sameName(m.name, n))?.lastLogin || "",
    };
  });

  // The app opens the chat from a list row: give it the user's current trade status so the right buttons show.
  for (const rows of Object.values(lists)) for (const x of rows) {
    const c = byId.get(x.id);
    if (c) { x.status = String(c.trade_status || ""); x.statusBy = String(c.trade_status_by || ""); x.statusAt = String(c.trade_status_at || ""); }
  }
  const body = { range: r, leads: leadRows.length, accounts: { total: acc.length, byApp, byTask, apps }, trade, bonus, members: perMember };
  return { body, lists };
}
