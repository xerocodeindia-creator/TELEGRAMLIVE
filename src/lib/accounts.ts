import crypto from "node:crypto";
import { readRows, upsertByClientId, type Row } from "@/lib/n8n";
import { IS_AISHA } from "@/lib/brand";

// Ashish Team (2 Dec 2026): each team member has his own ID + password, made by the admin in the app.
// n8n table aarohi_team_accounts: client_id = login ID (lowercase), name = name shown in the app,
// pass_hash = scrypt (salt:hash, never the password), active = "1" / "0".
// While the table is empty the old login (name + team password) still works; once the first ID exists,
// members can only log in with their own ID and a disabled ID is logged out within a minute.
// Team Dhruv v2.4 (6 Dec 2026): same, in aisha_team_accounts.
export const ACCOUNTS_TABLE = IS_AISHA ? "5kleY7haHJ4OUUHO" : "CHUd2yYZAH2nUYbZ";
export const ACCOUNTS_ON = true;
/** v8.6 (1 Jan 2027): "trade" = agent of the Telegram chats, "caller" = telecaller. A name has only one ID, so it is only one of them. */
export type Kind = "trade" | "caller";
export type Account = { id: string; name: string; active: boolean; hash: string; kind: Kind };

let cache: { at: number; list: Account[]; gone: string[]; rows: number } | null = null;
// v7.3 (27 Dec 2026): a deleted ID keeps its row with active = "deleted" and no password. It is in no list and can never log in; the name is
// remembered so the agent disappears from the team while his trades and earnings stay. The same ID or name can be made again.
const GONE = "deleted";

export async function listAccounts(fresh = false): Promise<Account[]> {
  if (!ACCOUNTS_ON) return [];
  if (!fresh && cache && Date.now() - cache.at < 60_000) return cache.list;
  const rows = await readRows(ACCOUNTS_TABLE, { max: 500 });
  const list = rows.filter((r: Row) => String(r.active) !== GONE).map((r: Row) => ({ id: String(r.client_id || "").toLowerCase(), name: String(r.name || "").trim(), active: String(r.active || "1") !== "0", hash: String(r.pass_hash || ""), kind: (String(r.kind || "") === "caller" ? "caller" : "trade") as Kind }))
    .filter(a => a.id && a.name).sort((a, b) => a.name.localeCompare(b.name));
  const gone = [...new Set(rows.filter((r: Row) => String(r.active) === GONE).map((r: Row) => String(r.name || "").trim()))].filter(n => n && !list.some(a => a.name.toLowerCase() === n.toLowerCase()));
  cache = { at: Date.now(), list, gone, rows: rows.length };
  return list;
}
/** Names whose ID was deleted (and not made again). */
export async function deletedNames(): Promise<string[]> { await listAccounts(); return cache?.gone || []; }
/** The same from the last read, for code that cannot wait. */
export const isDeleted = (name: string) => !!cache?.gone.some(n => n.toLowerCase() === name.trim().toLowerCase());
export async function removeAccount(id: string, by: string) { await upsertByClientId(ACCOUNTS_TABLE, id, { active: GONE, pass_hash: "", updated_by: by }); cache = null; }
/** The code he chose for deleting an ID (27 Dec 2026). Not a login password. */
export const DELETE_CODE = process.env.TEAM_DELETE_CODE || "0000";

export const normId = (v: unknown) => String(v ?? "").trim().toLowerCase();
/** v7.1 (26 Dec 2026): the admin writes only the name. The ID comes from it, the password is made here and shown to him once. */
export function freeId(name: string, taken: string[]) {
  const base = name.toLowerCase().normalize("NFKD").replace(/[^a-z0-9]/g, "").slice(0, 20) || "member";
  for (let i = 0; ; i++) { const id = (base.length < 3 ? base + "team" : base) + (i ? String(i + 1) : ""); if (!taken.includes(id)) return id; }
}
export function newPassword() { const c = "abcdefghjkmnpqrstuvwxyz23456789"; return Array.from({ length: 8 }, () => c[crypto.randomInt(c.length)]).join(""); }
export const validId = (id: string) => /^[a-z0-9._@-]{3,30}$/.test(id); // "@" allowed (4 Dec 2026: Jeetu@99 was refused)

export function hashPassword(pw: string) {
  const salt = crypto.randomBytes(16).toString("hex");
  return salt + ":" + crypto.scryptSync(pw, salt, 32).toString("hex");
}

export function checkPassword(pw: string, stored: string) {
  const [salt, hex] = stored.split(":");
  if (!salt || !hex) return false;
  const a = crypto.scryptSync(pw, salt, 32), b = Buffer.from(hex, "hex");
  return a.length === b.length && crypto.timingSafeEqual(a, b);
}

export async function saveAccount(id: string, data: Partial<{ name: string; pass_hash: string; active: string; kind: Kind }>, by: string) {
  await upsertByClientId(ACCOUNTS_TABLE, id, { ...data, updated_by: by });
  cache = null;
}

/** Login with own ID: the account, or null. */
export async function accountLogin(id: string, pw: string): Promise<Account | null> {
  const a = (await listAccounts(true)).find(x => x.id === normId(id));
  return a && a.active && checkPassword(pw, a.hash) ? a : null;
}

/** Telecallers whose ID is on. */
export async function listCallers(): Promise<string[]> { return (await listAccounts()).filter(a => a.kind === "caller" && a.active).map(a => a.name); }

/** A member session is still allowed: no IDs made yet (old login), or his ID exists and is active. */
export async function memberAllowed(name: string, kind: Kind = "trade"): Promise<boolean> {
  if (!ACCOUNTS_ON) return true;
  try {
    const list = await listAccounts();
    if (!list.length && !cache?.rows) return kind === "trade";
    return list.some(a => a.active && a.kind === kind && a.name.toLowerCase() === name.trim().toLowerCase());
  } catch { return true; } // n8n down: don't lock the whole team out
}
