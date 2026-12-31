import { autoMoves } from "@/lib/cover";
import { deletedNames } from "@/lib/accounts";
import type { Range } from "@/lib/admin-data";
import { callsIn, type Call } from "@/lib/calls";
import { earnedIn } from "@/lib/earn";
import { advanceIn, payouts, paySum, salaryFor } from "@/lib/payouts";
import { listPeople } from "@/lib/team";
import { TRADE_TEMPLATES } from "@/lib/trade-templates";
import { walletIn, walletOf } from "@/lib/wallet";
import { xlsx, type Cell, type Sheet } from "@/lib/xlsx";

// Ashish Team v8.1 (30 Dec 2026): Excel files of the agent wallets and of the team's earnings, for any dates, for everybody or one agent.
// The same functions as the app's screens, so both always show the same numbers. The wallet is never taken off the earnings.
const IST = 5.5 * 3600 * 1000;
const at = (t: number) => new Date(t + IST).toISOString();
const time = (t: number) => { const s = at(t), h = +s.slice(11, 13); return `${h % 12 || 12}:${s.slice(14, 16)} ${h < 12 ? "AM" : "PM"}`; };
const span = (r: Range) => r.from === r.to ? r.from : `${r.from} to ${r.to}`;
const appName = (k: string) => TRADE_TEMPLATES.find(t => t.key === k)?.name || k;
async function names(one: string) { return one ? [one.replace(/ \(deleted\)$/, "")] : [...new Set([...(await listPeople()).map(m => m.name), ...await deletedNames().catch(() => [])])]; }
const sum = (l: number[]) => l.reduce((a, b) => a + b, 0);

export async function earningsWorkbook(r: Range, one: string) {
  const all = (await Promise.all((await names(one)).map(async name => ({ name, adv: await advanceIn(name, r), sal: await salaryFor(name, r), ...await earnedIn(name, r) })))).filter(x => one || x.list.length || x.adv).sort((a, b) => (b.p.made - b.p.cut) - (a.p.made - a.p.cut));
  const of = (x: { p: { parts: { rs: number; n: number; shared: boolean }[] } }, shared: boolean) => sum(x.p.parts.filter(p => p.shared === shared).map(p => p.rs * p.n));
  const how = (x: { p: { parts: { rs: number; n: number; shared: boolean }[] } }) => x.p.parts.map(p => `${p.n} ${p.shared ? "shared " : ""}x Rs ${p.rs}`).join(" + ");
  const total: Sheet = { name: "Total", widths: [24, 10, 34, 16, 14, 12, 18, 14, 14, 14], head: [3], total: [all.length + 4], rows: [[`${one || "Team"} earnings — ${span(r)}`], [],
    ["Agent", "Trades", "How it is made", "Full trades Rs", "Shared Rs", "Cut Rs", "Total earned Rs", "Advance Rs", "Salary paid Rs", "Left to pay Rs"],
    ...all.map(x => [x.name, x.p.trades, how(x), of(x, false), of(x, true), x.p.cut, x.p.made - x.p.cut, x.adv, x.sal, x.p.made - x.p.cut - x.adv - x.sal] as Cell[]),
    ["TOTAL", sum(all.map(x => x.p.trades)), "", sum(all.map(x => of(x, false))), sum(all.map(x => of(x, true))), sum(all.map(x => x.p.cut)), sum(all.map(x => x.p.made - x.p.cut)), sum(all.map(x => x.adv)), sum(all.map(x => x.sal)), sum(all.map(x => x.p.made - x.p.cut - x.adv - x.sal))]] };
  const days = [...new Set(all.flatMap(x => x.days.map(d => d.day)))].sort(), net = (x: typeof all[number], d: string) => { const y = x.days.find(z => z.day === d); return y ? y.made - y.cut : 0; };
  const daily: Sheet = one
    ? { name: "Date wise", widths: [14, 10, 14, 12, 16], head: [1], total: [days.length + 2], rows: [["Date", "Trades", "Earned Rs", "Cut Rs", "To pay Rs"], ...days.map(d => { const y = all[0].days.find(z => z.day === d)!; return [d, y.trades, y.made, y.cut, y.made - y.cut] as Cell[]; }), ["TOTAL", all[0].p.trades, all[0].p.made, all[0].p.cut, all[0].p.made - all[0].p.cut]] }
    : { name: "Date wise", widths: [14, ...all.map(() => 16), 14], head: [1], total: [days.length + 2], rows: [["Date", ...all.map(x => x.name), "Total Rs"], ...days.map(d => [d, ...all.map(x => net(x, d)), sum(all.map(x => net(x, d)))] as Cell[]), ["TOTAL", ...all.map(x => x.p.made - x.p.cut), sum(all.map(x => x.p.made - x.p.cut))]] };
  const list = all.flatMap(x => x.list.map(m => ({ who: x.name, m }))).sort((a, b) => a.m.t - b.m.t);
  const each: Sheet = { name: "Every trade", widths: [13, 11, 20, 26, 12, 12, 40], head: [1], total: [list.length + 2], rows: [["Date", "Time", "Agent", "Client", "App", "Rs", "Note"],
    ...list.map(({ who, m }) => [at(m.t).slice(0, 10), time(m.t), who, m.kind === "fine" ? "Fine" : m.user || m.chatId, m.app ? appName(m.app) : "", m.amount, m.note] as Cell[]), ["TOTAL", "", "", "", "", sum(list.map(x => x.m.amount)), ""]] };
  return xlsx([total, daily, each]);
}

export async function walletWorkbook(r: Range, one: string) {
  const all = (await Promise.all((await names(one)).map(async name => ({ name, w: await walletOf(name), ...await walletIn(name, r) })))).filter(x => one || x.w.active);
  const total: Sheet = { name: "Total", widths: [24, 14, 12, 14, 18], head: [3], total: [all.length + 4], rows: [[`${one || "Agent"} wallet — ${span(r)}`], [], ["Agent", "Given Rs", "Payments", "Spent Rs", "Balance now Rs"],
    ...all.map(x => [x.name, x.p.given, x.p.n, x.p.spent, x.w.balance] as Cell[]), ["TOTAL", sum(all.map(x => x.p.given)), sum(all.map(x => x.p.n)), sum(all.map(x => x.p.spent)), sum(all.map(x => x.w.balance))]] };
  const days = all.flatMap(x => x.days.map(d => ({ who: x.name, ...d }))).sort((a, b) => a.day < b.day ? -1 : a.day > b.day ? 1 : a.who.localeCompare(b.who));
  const daily: Sheet = { name: "Date wise", widths: [14, 24, 14, 12, 14], head: [1], total: [days.length + 2], rows: [["Date", "Agent", "Given Rs", "Payments", "Spent Rs"], ...days.map(d => [d.day, d.who, d.given, d.n, d.spent] as Cell[]), ["TOTAL", "", sum(days.map(d => d.given)), sum(days.map(d => d.n)), sum(days.map(d => d.spent))]] };
  const list = all.flatMap(x => x.list.map(m => ({ who: x.name, m }))).sort((a, b) => a.m.t - b.m.t);
  const each: Sheet = { name: "Every payment", widths: [13, 11, 20, 26, 12, 12, 30], head: [1], rows: [["Date", "Time", "Agent", "Client", "App", "Rs", "Note"],
    ...list.map(({ who, m }) => [at(m.t).slice(0, 10), time(m.t), who, m.kind === "pay" ? m.user || m.chatId : m.kind === "fix" ? "Balance corrected" : "Added by admin", m.app ? appName(m.app) : "", m.amount, m.note] as Cell[])] };
  return xlsx([total, daily, each]);
}

/** v8.4: what the admin sent to the agents, funds and advance apart. */
export async function payoutsWorkbook(r: Range, one: string) {
  const list = (await payouts(one.replace(/ \(deleted\)$/, ""), r)).reverse(), who = [...new Set(list.map(x => x.member))].sort(), all = paySum(list);
  const total: Sheet = { name: "Total", widths: [24, 12, 14, 14, 14, 16], head: [3], total: [who.length + 4], rows: [[`Paid to ${one || "agents"} — ${span(r)}`], [], ["Agent", "Payments", "Funds Rs", "Advance Rs", "Salary Rs", "Total Rs"],
    ...who.map(n => { const s = paySum(list.filter(x => x.member === n)); return [n, s.n, s.funds, s.advance, s.salary, s.funds + s.advance + s.salary] as Cell[]; }), ["TOTAL", all.n, all.funds, all.advance, all.salary, all.funds + all.advance + all.salary]] };
  const each: Sheet = { name: "Every payment", widths: [13, 11, 22, 12, 12, 40], head: [1], total: [list.length + 2], rows: [["Date", "Time", "Agent", "Type", "Rs", "Note"],
    ...list.map(x => [at(x.t).slice(0, 10), time(x.t), x.member, x.kind === "funds" ? "Funds" : x.kind === "salary" ? "Salary " + x.month : "Advance", x.amount, x.note] as Cell[]), ["TOTAL", "", "", "", all.funds + all.advance + all.salary, ""]] };
  return xlsx([total, each]);
}

const OUT: Record<Exclude<Call["result"], "undo">, string> = { done: "Trade done", interested: "Interested", later: "Call later", noanswer: "No answer", notint: "Not interested", wrong: "Wrong number" };
/** v8.6: the calls of the telecallers. */
export async function callsWorkbook(r: Range, one: string) {
  const { list: every, days } = await callsIn(one, r), list = every.filter(c => c.result !== "undo"), who = [...new Set(list.map(c => c.caller))].sort(), row = (n: string, l: typeof list, back = every.filter(c => c.result === "undo" && (n === "TOTAL" || c.caller === n)).length) => [n, l.length, l.filter(c => c.result !== "noanswer" && c.result !== "wrong").length, ...(["done", "interested", "later", "noanswer", "notint", "wrong"] as const).map(k => l.filter(c => c.result === k).length - (k === "done" ? back : 0))] as Cell[];
  const total: Sheet = { name: "Total", widths: [24, 10, 12, 12, 12, 12, 12, 14, 14], head: [3], total: [who.length + 4], rows: [[`${one || "Telecallers"} calls — ${span(r)}`], [], ["Telecaller", "Calls", "Talked", ...Object.values(OUT)], ...who.map(n => row(n, list.filter(c => c.caller === n))), row("TOTAL", list)] };
  const daily: Sheet = { name: "Date wise", widths: [14, 10, 12, 12, 12], head: [1], rows: [["Date", "Calls", "Talked", "Interested", "Trades"], ...days.slice().reverse().map(d => [d.day, d.calls, d.talked, d.interested, d.done] as Cell[])] };
  const each: Sheet = { name: "Every call", widths: [13, 11, 20, 26, 14, 16, 12, 40], head: [1], rows: [["Date", "Time", "Telecaller", "Name", "Number", "Result", "App", "Note"], ...list.slice().reverse().map(c => [at(c.t).slice(0, 10), time(c.t), c.caller, c.name, c.phone, c.result === "undo" ? "" : OUT[c.result], c.app ? appName(c.app) : "", c.note] as Cell[])] };
  return xlsx([total, daily, each]);
}

/** v8.7: the record of Auto transfer: every chat with name and number, from whom to whom and why, and the sum of each agent. */
export async function movesWorkbook(r: Range) {
  const l = (await autoMoves(r)).reverse(), WHY: Record<string, string> = { slow: "No reply for 6 min", away: "Agent offline", break: "Agent on leave" };
  const names = [...new Set(l.flatMap(x => [x.from, x.to]))].sort(), n = (f: (x: (typeof l)[number]) => boolean) => l.filter(f).length;
  const each: Sheet = { name: "Every chat", widths: [13, 11, 26, 16, 16, 20, 20, 20], head: [1], rows: [["Date", "Time", "Client", "Number", "Telegram ID", "From", "To", "Why"], ...l.map(x => [at(x.t).slice(0, 10), time(x.t), x.name, x.phone, x.id, x.from, x.to, WHY[x.why] || x.why] as Cell[])] };
  const total: Sheet = { name: "Agents", widths: [24, 22, 18, 18, 14, 14], head: [3], total: [names.length + 4], rows: [[`Auto transfer — ${span(r)}`], [], ["Agent", "Went: no reply", "Went: offline", "Went: leave", "Went, all", "Got"],
    ...names.map(k => [k, n(x => x.from === k && x.why === "slow"), n(x => x.from === k && x.why === "away"), n(x => x.from === k && x.why === "break"), n(x => x.from === k), n(x => x.to === k)] as Cell[]),
    ["TOTAL", n(x => x.why === "slow"), n(x => x.why === "away"), n(x => x.why === "break"), l.length, l.length]] };
  return xlsx([total, each]);
}
