import { loadData, rangeFor, trades, type Range } from "@/lib/admin-data";
import { listAccounts } from "@/lib/accounts";
import { isTraining } from "@/lib/training-name";
import { listMembers } from "@/lib/team";
import { xlsx } from "@/lib/xlsx";

// ASHISH TEAM leaderboard (27 Dec 2026): trades done by each member in Angel, Choice and 5paisa. Only counts, no user data.
// The app works out totals, ranks and the team total itself. was = his rank in the time before (yesterday / the 7 days before), left out when not known.
export const BOARD_APPS = ["angel", "choice", "5paisa"] as const;
export type BoardRow = { name: string; angel: number; choice: number; "5paisa": number; was?: number };
export type Board = { from: string; to: string; goal: number; other: number; members: BoardRow[] };
type Trade = { id: string; event: string; by: string; campaign: string; t: number };
const key = (s: string) => s.replace(/\s+/g, " ").trim().toLowerCase();
export const totalOf = (m: BoardRow) => BOARD_APPS.reduce((n, a) => n + m[a], 0);

/** One user counts once per member and app, exactly like the lists behind the numbers ("member:<name>:done:=angel"). */
export function rowsOf(list: Trade[], names: string[]): { rows: BoardRow[]; other: number } {
  const last = new Map<string, Trade>();
  for (const x of [...list].sort((a, b) => a.t - b.t)) if (x.event === "done" && x.by) last.set([key(x.by), x.id, key(x.campaign)].join("|"), x);
  const m = new Map<string, BoardRow>(names.map(n => [key(n), { name: n, angel: 0, choice: 0, "5paisa": 0 }]));
  let other = 0;
  for (const x of last.values()) {
    const a = BOARD_APPS.find(k => k === key(x.campaign));
    if (!a) { other++; continue; }
    if (!m.has(key(x.by))) m.set(key(x.by), { name: x.by.trim(), angel: 0, choice: 0, "5paisa": 0 });
    m.get(key(x.by))![a]++;
  }
  return { rows: [...m.values()].sort((a, b) => totalOf(b) - totalOf(a) || a.name.localeCompare(b.name)), other };
}

const DAY = 86400000, back = (d: string, n: number) => new Date(Date.parse(d + "T12:00:00Z") - n * DAY).toISOString().slice(0, 10);
export async function board(k: "today" | "7d" | "month"): Promise<Board> {
  const r = rangeFor(k), before: Range | null = k === "today" ? rangeFor("yesterday") : k === "7d" ? { from: back(r.from, 7), to: back(r.from, 1), label: "" } : null;
  const [d, members, accounts] = await Promise.all([loadData(r), listMembers(), listAccounts().catch(() => [])]);
  const on = new Set(accounts.filter(a => a.active && !isTraining(a.name)).map(a => key(a.name)));
  const list = members.filter(m => !accounts.length || on.has(key(m.name)));
  const { rows, other } = rowsOf(trades(d.history, r), list.map(m => m.name));
  if (before && d.from && d.from <= before.from) {
    let n = 0;
    for (const x of rowsOf(trades(d.history, before), []).rows) { n++; const now = rows.find(y => key(y.name) === key(x.name)); if (now && totalOf(x) > 0) now.was = n; }
  }
  const days = Math.round((Date.parse(r.to) - Date.parse(r.from)) / DAY) + 1;
  return { from: r.from, to: r.to, goal: list.reduce((n, m) => n + (m.target || 0), 0) * days, other, members: rows };
}

export async function boardWorkbook(k: "today" | "7d" | "month") {
  const b = await board(k), rows = b.members.map((m, i) => [totalOf(m) > 0 ? i + 1 : "", m.name, m.angel, m.choice, m["5paisa"], totalOf(m)]);
  return { from: b.from, to: b.to, file: xlsx([{ name: "Leaderboard", widths: [8, 26, 10, 10, 10, 10], head: [1], rows: [["Rank", "Member", "Angel", "Choice", "5paisa", "Total"], ...rows] }]) };
}
