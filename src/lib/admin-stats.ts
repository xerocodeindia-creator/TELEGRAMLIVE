import { isOld } from "@/lib/old-chats";
import type { Row } from "@/lib/n8n";
import { sameName } from "@/lib/auth";
import { TEAM_APPS, IS_AISHA } from "@/lib/brand";
import { toMillis } from "@/lib/mappers";
import { rangeFor, accounts, trades, inRange, istDay, type Range } from "@/lib/admin-data";
import type { Member } from "@/lib/team";
import { lastReply } from "@/lib/reply-times";
import { isDeleted } from "@/lib/accounts";

// Ashish Team master admin numbers (1 Dec 2026). Every number follows the chosen date filter, and every number
// has a list behind it (/api/admin/list?key=…) so the admin can tap it and see exactly those people + phone numbers.
export type ListRow = { id: string; name: string; phone: string; info: string; t: number; status?: string; statusBy?: string; statusAt?: string };
type Data = { from?: string; clients: Row[]; history: Row[]; bonusSent: Map<string, number>; bonusTimes?: Map<string, number[]>; bonusApps?: { id: string; t: number; app: string }[] };

const phoneOf = (c?: Row) => String(c?.phone_number || "").replace(/\D/g, "").replace(/^91(?=\d{10}$)/, "");
// Ashish Team v3.0 (24 Dec 2026): funds / done / not interested are shown per trade app, never mixed.
const SPLIT_APPS = ["choice", "angel", "hdfc", "other"] as const;
const splitApp = (campaign: string) => { const c = campaign.trim().toLowerCase(); return c === "choice" || c === "angel" || c === "hdfc" ? c : "other"; };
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
  const apps = [...TEAM_APPS.map(([, a]) => a).filter(a => IS_AISHA || a !== "HDFC SKY" || acc.some(x => x.app === a)), ...[...new Set(acc.map(a => a.app))].filter(a => !TEAM_APPS.some(([, x]) => x === a))];
  // v5.0: the 3rd task running now = what most people of the last 2 days have as their 3rd task. Its tile shows even at 0.
  const live = new Map<string, number>();
  if (!IS_AISHA) for (const c of d.clients) { const m = /^task_3_(5paisa|upstox|zerodha|stocko|hdfc)$/.exec(String(c.current_task || "")); if (m && toMillis(c.createdAt) > Date.now() - 2 * 86400000) live.set(m[1], (live.get(m[1]) || 0) + 1); }
  const top = [...live.entries()].sort((a, b) => b[1] - a[1])[0]?.[0];
  const liveApp = top ? ({ "5paisa": "5paisa", upstox: "Upstox", zerodha: "Zerodha", stocko: "Stocko", hdfc: "HDFC SKY" } as Record<string, string>)[top] : "";
  if (liveApp && !apps.includes(liveApp)) apps.push(liveApp);
  const byApp: Record<string, number> = {};
  for (const app of apps) byApp[app] = put("app:" + app, acc.filter(a => a.app === app).map(accRow));
  const byTask = [1, 2, 3].map(n => put("task:" + n, acc.filter(a => Math.min(3, a.taskNo) === n).map(accRow)));

  // Trade / funds: one row per user and event (the last time it happened in the range).
  const tr = trades(d.history, r);
  // Both apps (Team Dhruv too since 1 Dec 2026): each user counts once per event.
  const lastEvent = (ev: string, who?: string, app?: string, campaign?: string) => {
    const m = new Map<string, (typeof tr)[number]>();
    // Ashish Team (2 Dec 2026): a user can have a trade in more than one app — count once per user AND app.
    tr.forEach(x => { if (x.event === ev && (!who || sameName(x.by, who)) && (!app || splitApp(x.campaign) === app) && (!campaign || (x.campaign.trim().toLowerCase() || "others") === campaign)) m.set(x.id + "|" + (x.campaign || ""), x); });
    return [...m.values()].sort((a, b) => a.t - b.t).map(x => ({ id: x.id, name: x.name || String(byId.get(x.id)?.first_name || ""), phone: phoneOf(byId.get(x.id)), info: `${EVENT_NAME[x.event] || x.event}${x.by ? " · " + x.by : ""}${x.campaign ? " · " + x.campaign : ""}`, t: x.t }));
  };
  const trade = { payment: put("payment", lastEvent("payment_sent")), done: put("done", lastEvent("done")), notInt: put("notInt", lastEvent("not_interested")) };
  // Same numbers per app, each with its own list: "done:choice", "member:<name>:done:choice" …
  const perApp = (prefix: string, who?: string) => Object.fromEntries(SPLIT_APPS.map(a => [a, {
    payment: put(`${prefix}payment:${a}`, lastEvent("payment_sent", who, a)),
    done: put(`${prefix}done:${a}`, lastEvent("done", who, a)),
    notInt: put(`${prefix}notInt:${a}`, lastEvent("not_interested", who, a)),
  }]));
  const tradeByApp = perApp("");
  // Trades done per day (up to 7 days ending on the last day of the range), Choice and Angel apart, for the chart.
  const daily: { d: string; choice: number; angel: number; accounts: number }[] = [];
  for (let i = 6; i >= 0; i--) {
    const day = istDay(Date.parse(r.to + "T12:00:00Z") - i * 86400000);
    if (d.from && day < d.from) continue;
    const one = { from: day, to: day, label: day }, set = { choice: new Set<string>(), angel: new Set<string>() };
    for (const x of trades(d.history, one)) { const a = splitApp(x.campaign); if (x.event === "done" && (a === "choice" || a === "angel")) set[a].add(x.id); }
    daily.push({ d: day, choice: set.choice.size, angel: set.angel.size, accounts: accounts(d.clients, one).length });
  }

  // Bonus users: counted on the day their Bonus Ready message went out.
  const status = (c: Row) => String(c.trade_status || "");
  const bonusAll = d.clients.filter(c => String(c.bonus_status || "") && /^\d+$/.test(String(c.client_id || "")));
  // Team Dhruv too (1 Dec 2026): Aisha logs the send in aisha_conversation_messages (event_key …_out_bonus_step1_…).
  // Ashish Team (24 Dec 2026): a second bonus (Angel after Choice) counts on its own day too, and "Replied" is a real
  // message from the user after it. bonus_status is only the fallback until the first chat load after a restart.
  const sentAt = (c: Row) => { const id = String(c.client_id); return (IS_AISHA ? undefined : d.bonusTimes?.get(id)?.filter(t => inRange(t, r)).sort((a, b) => a - b)[0]) || d.bonusSent.get(id) || 0; };
  const replied = (c: Row) => IS_AISHA || !lastReply.size ? c.bonus_status === "step2" : (lastReply.get(String(c.client_id)) || 0) > sentAt(c);
  const bonusIn = bonusAll.filter(c => inRange(sentAt(c), r));
  const bRow = (c: Row) => ({ id: String(c.client_id), name: String(c.first_name || ""), phone: phoneOf(c),
    info: [replied(c) ? "Replied" : "No reply", status(c) ? EVENT_NAME[status(c)] || status(c) : "Open", String(c.assigned_to || "") ? "👤 " + c.assigned_to : ""].filter(Boolean).join(" · "),
    t: sentAt(c) });
  const open = bonusIn.filter(c => !["done", "not_interested"].includes(status(c)));
  const openAll = bonusAll.filter(c => !["done", "not_interested"].includes(status(c)) && !isOld(c.client_id));
  const gotFunds = new Set(d.history.filter(h => h.event === "payment_sent").map(h => String(h.client_id)));
  const bonus = {
    total: put("bonus:sent", bonusIn.map(bRow)),
    replied: put("bonus:replied", bonusIn.filter(replied).map(bRow)),
    noReply: put("bonus:noReply", bonusIn.filter(c => IS_AISHA ? c.bonus_status === "step1" : !replied(c)).map(bRow)),
    active: put("bonus:open", open.map(bRow)),
    // v5.0 (25 Dec 2026): the total line under the members.
    interested: put("bonus:interested", bonusIn.filter(c => replied(c) && status(c) !== "not_interested").map(bRow)),
    notInterested: put("bonus:notInterested", bonusIn.filter(c => status(c) === "not_interested").map(bRow)),
    funds: put("bonus:funds", bonusIn.filter(c => gotFunds.has(String(c.client_id))).map(bRow)),
    unassigned: put("bonus:unassigned", open.filter(c => !String(c.assigned_to || "").trim()).map(bRow)),
    // "Give users" works on every open user, not only on the chosen dates: the app shows these numbers before it asks "Sure?".
    allActive: openAll.length,
    allUnassigned: openAll.filter(c => !String(c.assigned_to || "").trim()).length,
  };

  // v6.0 (25 Dec 2026): trade messages, one line per app the message was about: sent, replied, not interested.
  const msgApps: Record<string, { sent: number; replied: number; notInt: number }> = {};
  if (!IS_AISHA) {
    const by = new Map<string, Map<string, number>>();
    for (const x of d.bonusApps || []) {
      if (!inRange(x.t, r)) continue;
      const app = x.app || splitApp(String(byId.get(x.id)?.trade_campaign || ""));
      const m = by.get(app) || by.set(app, new Map()).get(app)!;
      m.set(x.id, Math.max(m.get(x.id) || 0, x.t));
    }
    for (const k of ["angel", "choice", "5paisa"]) if (!by.has(k)) by.set(k, new Map());
    const said = new Map<string, number>();
    for (const h of d.history) if (h.event === "not_interested") { const id = String(h.client_id), t = toMillis(h.at); said.set(id, Math.max(said.get(id) || 0, t)); }
    for (const app of [...by.keys()].sort((a, b) => ["angel", "choice", "5paisa"].indexOf(a) - ["angel", "choice", "5paisa"].indexOf(b) || a.localeCompare(b))) {
      const people = [...by.get(app)!];
      const row = ([id, t]: [string, number]) => { const c = byId.get(id); return { id, name: String(c?.first_name || ""), phone: phoneOf(c), info: "Trade message", t }; };
      msgApps[app] = {
        sent: put(`msg:sent:${app}`, people.map(row)),
        replied: put(`msg:replied:${app}`, people.filter(([id, t]) => { const c = byId.get(id); return lastReply.size ? (lastReply.get(id) || 0) > t : c?.bonus_status === "step2"; }).map(row)),
        notInt: put(`msg:notInt:${app}`, people.filter(([id, t]) => (said.get(id) || 0) > t || status(byId.get(id) || {}) === "not_interested").map(row)),
      };
    }
    const did = (k: string, what: string) => new Set(lists[`msg:${what}:${k}`].map(x => x.id));
    put("msg:sent", Object.keys(msgApps).flatMap(k => { const rep = did(k, "replied"), no = did(k, "notInt"); return lists[`msg:sent:${k}`].map(x => ({ ...x, info: `${k.charAt(0).toUpperCase() + k.slice(1)} · ${no.has(x.id) ? "Not interested" : rep.has(x.id) ? "Replied" : "No reply"}` })); }));
  }
  // v6.0: how many of the new people of these dates opened at least one account.
  const newIds = new Set(leadRows.map(x => x.id)), opened = new Map<string, (typeof acc)[number]>();
  for (const a of acc) if (newIds.has(a.id) && !opened.has(a.id)) opened.set(a.id, a);
  put("leads:phone", leadRows.filter(x => x.phone));
  const leadsOpened = put("leads:opened", [...opened.values()].map(accRow));

  // Team members (same date filter). "Open users" = bonus users of this range given to the member and not finished.
  const names = new Map<string, string>();
  for (const m of members) names.set(m.name.toLowerCase(), m.name);
  for (const c of d.clients) { const a = String(c.assigned_to || "").trim(); if (a && !names.has(a.toLowerCase())) names.set(a.toLowerCase(), a); }
  for (const x of tr) if (x.by && !names.has(x.by.toLowerCase())) names.set(x.by.toLowerCase(), x.by);
  const today = rangeFor("today");
  const todayTr = trades(d.history, today);
  // v7.3 (27 Dec 2026): the member card shows every running campaign by its own name (5paisa was inside "other"), and today against
  // yesterday till the same time. Angel, Choice and 5paisa always; any other app as soon as it has a trade in these dates.
  const campaignOf = (c: string) => c.trim().toLowerCase() || "others";
  const FIXED = ["angel", "choice", "5paisa"];
  const running = IS_AISHA ? [] : [...FIXED, ...[...new Set(tr.map(x => campaignOf(x.campaign)))].filter(k => !FIXED.includes(k)).sort()];
  const yDay = istDay(Date.now() - 86400000), knowsYesterday = !IS_AISHA && (!d.from || d.from <= yDay);
  const yesterdayTr = knowsYesterday ? trades(d.history, { from: yDay, to: yDay, label: "" }).filter(x => x.event === "done" && x.t <= Date.now() - 86400000) : [];
  const perMember = [...names.values()].filter(n => IS_AISHA || !isDeleted(n)).sort((a, b) => a.localeCompare(b)).map(n => {
    const k = (f: string) => `member:${n}:${f}`;
    const todayList = todayTr.filter(x => x.event === "done" && sameName(x.by, n));
    const todayDone = new Set(todayList.map(x => x.id)).size;
    return {
      name: n,
      assigned: put(k("assigned"), open.filter(c => sameName(String(c.assigned_to || ""), n)).map(bRow)),
      // v5.0: everyone given to him who got the message in these dates (also finished ones), and how many answered.
      given: put(k("given"), bonusIn.filter(c => sameName(String(c.assigned_to || ""), n)).map(bRow)),
      replied: put(k("replied"), bonusIn.filter(c => sameName(String(c.assigned_to || ""), n) && replied(c)).map(bRow)),
      won: bonusIn.filter(c => sameName(String(c.assigned_to || ""), n) && replied(c) && status(c) === "done").length, // v7.3: conversion = traded of those who answered
      payment: put(k("payment"), lastEvent("payment_sent", n)),
      done: put(k("done"), lastEvent("done", n)),
      notInt: put(k("notInt"), lastEvent("not_interested", n)),
      openAll: openAll.filter(c => sameName(String(c.assigned_to || ""), n)).length,
      byApp: perApp(`member:${n}:`, n),
      ...(IS_AISHA ? {} : {
        apps: running.map(a => ({ key: a, payment: put(k(`payment:=${a}`), lastEvent("payment_sent", n, undefined, a)), done: put(k(`done:=${a}`), lastEvent("done", n, undefined, a)), notInt: put(k(`notInt:=${a}`), lastEvent("not_interested", n, undefined, a)) })),
        ...(knowsYesterday ? { yesterdayDone: new Set(yesterdayTr.filter(x => sameName(x.by, n)).map(x => x.id)).size } : {}),
      }),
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
  // v7.3 (27 Dec 2026): the "App Layers" graph of the home page: accounts of each app added up over the time of the range, in 48 steps.
  const a0 = Date.parse(r.from + "T00:00:00Z") - 5.5 * 3600000, a1 = Math.min(Date.now(), Date.parse(r.to + "T00:00:00Z") - 5.5 * 3600000 + 86400000), STEPS = 48;
  const graph = IS_AISHA || a1 <= a0 ? undefined : { from: a0, to: a1, apps: apps.filter(a => byApp[a] > 0).map(app => {
    const v = new Array(STEPS + 1).fill(0);
    for (const x of acc) if (x.app === app) v[Math.min(STEPS, Math.max(1, Math.ceil((x.t - a0) / (a1 - a0) * STEPS)))]++;
    for (let i = 1; i <= STEPS; i++) v[i] += v[i - 1];
    return { app, v };
  }) };
  const body = { range: r, graph, leads: leadRows.length, leadsWithPhone: leadRows.filter(x => x.phone).length, accounts: { total: acc.length, byApp, byTask, apps, liveApp }, trade, tradeByApp, daily, bonus, msgApps, leadsOpened, members: perMember };
  return { body, lists };
}
