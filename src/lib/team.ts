import { n8nConfig, readRows, findByColumn, upsertByClientId, type Row } from "@/lib/n8n";
import { getSession } from "@/lib/auth";
import { waitUntil } from "@vercel/functions";
import { deletedNames, listAccounts, listCallers } from "@/lib/accounts";
import { isTraining } from "@/lib/training-name";

// Ashish Team (Aarohi) team members: name, daily target, last login. n8n data table aarohi_team_members.
import { IS_AISHA, TEAM_MEMBERS_TABLE } from "@/lib/brand";
export const TEAM_TABLE = TEAM_MEMBERS_TABLE;
export type Member = { name: string; target: number; lastLogin: string };

let cache: { at: number; list: Member[] } | null = null;

export async function listMembers(fresh = false): Promise<Member[]> {
  if (!fresh && cache && Date.now() - cache.at < 60000) return cache.list;
  const rows = await readRows(TEAM_TABLE, { max: 500 }).catch(() => [] as Row[]);
  const seen = new Map<string, Member>();
  for (const r of rows) {
    const name = String(r.name || "").trim();
    if (!name || isTraining(name)) continue; // practice logins are no agents
    const k = name.toLowerCase();
    const m = { name, target: Number(r.target) || 0, lastLogin: String(r.last_login || "") };
    const old = seen.get(k);
    if (!old || m.lastLogin > old.lastLogin) seen.set(k, { ...m, target: m.target || old?.target || 0 });
  }
  // 24 Dec 2026: a member whose ID was just made shows at once, not only after his first login (Ansh and Sana were missing).
  for (const a of await listAccounts(fresh).catch(() => [])) if (a.active && !isTraining(a.name) && !seen.has(a.name.toLowerCase())) seen.set(a.name.toLowerCase(), { name: a.name, target: 0, lastLogin: "" });
  for (const n of await deletedNames().catch(() => [])) seen.delete(n.toLowerCase()); // v7.3
  for (const a of await listAccounts().catch(() => [])) if (a.kind === "caller") seen.delete(a.name.toLowerCase()); // v8.6: telecallers get no Telegram chats
  cache = { at: Date.now(), list: [...seen.values()].sort((a, b) => a.name.localeCompare(b.name)) };
  return cache.list;
}

/** v8.6: everybody who earns: the agents and the telecallers. For money, bank accounts and payments, never for chats. */
export async function listPeople(): Promise<Member[]> {
  const [m, c] = await Promise.all([listMembers(), listCallers().catch(() => [])]);
  return [...m, ...c.map(name => ({ name, target: 0, lastLogin: "" }))].sort((a, b) => a.name.localeCompare(b.name));
}

async function upsertByName(name: string, data: Row) {
  const { baseUrl, apiKey } = n8nConfig();
  const res = await fetch(new URL(`/api/v1/data-tables/${encodeURIComponent(TEAM_TABLE)}/rows/upsert`, baseUrl), {
    method: "POST",
    headers: { "X-N8N-API-KEY": apiKey, "Content-Type": "application/json", Accept: "application/json" },
    body: JSON.stringify({ filter: { type: "and", filters: [{ columnName: "name", condition: "eq", value: name }] }, data: { name, ...data }, returnData: false }),
    cache: "no-store",
  });
  if (!res.ok) throw new Error(`n8n returned ${res.status}`);
  cache = null;
}

/** An ID was made / switched off: read the list again on the next open. */
export function forgetMembers() { cache = null; }

/** A team member logged in from the app: added automatically (new members need no setup). */
export async function touchMember(name: string) {
  const list = await listMembers();
  const known = list.find(m => m.name.toLowerCase() === name.toLowerCase());
  await upsertByName(known ? known.name : name, { last_login: new Date().toISOString() });
}

export async function setTarget(name: string, target: number) {
  const list = await listMembers();
  const known = list.find(m => m.name.toLowerCase() === name.toLowerCase());
  await upsertByName(known ? known.name : name, { target: Math.max(0, Math.min(1000, Math.round(target))) });
}

/** Ashish Team member access to one user (Aarohi only): not another member's user, and not a user already Done.
 *  Returns an error text, or "" when allowed. Master / website / Aisha: always allowed. */
/** Who a user belongs to: assigned_to, or (older users, before "Give users") whoever set his trade status. */
export function ownerOf(row: Row): string {
  return String(row.assigned_to || "").trim() || (String(row.trade_status || "") ? String(row.trade_status_by || "").trim() : "");
}

export function memberBlock(row: Row | undefined, role: string, name: string, isAisha: boolean): string {
  if (isAisha || role !== "member" || !row) return "";
  const assigned = ownerOf(row);
  if (assigned && assigned.toLowerCase() !== name.trim().toLowerCase()) return "Ye user kisi aur team member ko diya gaya hai";
  if (String(row.trade_status || "") === "done") return "Trade Done — ye chat band hai";
  return "";
}

/** Ashish Team (2 Dec 2026): before a member sends a message / photo — another member's user is refused,
 *  a Done user is refused, and an unassigned user becomes this member's (first one to message gets him).
 *  Master / website / Team Dhruv: always allowed, nothing changes. Returns an error text or "". */
export async function memberGate(chatId: string): Promise<string> {
  // Team Dhruv too since v2.4 (6 Dec 2026).
  const s = await getSession();
  if (!s || s.role !== "member") return "";
  if (!IS_AISHA && chatId === "1") return "This is a message from the admin. You cannot answer here."; // v8.0, NOTE_CHAT
  const { tables } = n8nConfig();
  // v7.7 (28 Dec 2026): from the live memory when it is seconds old, so a reply does not wait for the table.
  const row = (IS_AISHA ? undefined : (await import("@/lib/tq-live")).clientRow(chatId)) || await findByColumn(tables.clients, "client_id", chatId).catch(() => undefined);
  const block = memberBlock(row, s.role, s.name, false);
  if (block) return block;
  if (row && !ownerOf(row)) waitUntil(upsertByClientId(tables.clients, chatId, { assigned_to: s.name }).catch(() => undefined));
  return "";
}
