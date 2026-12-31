import { findByColumn, upsertByClientId } from "@/lib/n8n";
import { IS_AISHA } from "@/lib/brand";
import { REVENUE_TABLE } from "@/lib/revenue";

// 31 Dec 2026, the admin: every chat from before 15 Dec goes out of the app, for all agents and in every section. Nothing is deleted: the ids are
// in the settings row client_id = old_chats (a JSON list). Trades, earnings and reports still count them. A user who writes again comes back
// by himself and leaves the list. An empty list shows everybody again.
export const OLD_CUT = Date.parse("2026-12-15T00:00:00+05:30");
const g = globalThis as unknown as { __oldChats?: Set<string> };
export const isOld = (id: unknown) => !!g.__oldChats?.has(String(id));
export const oldCount = () => g.__oldChats?.size || 0;
export function readIds(value: unknown): Set<string> { try { const l = JSON.parse(String(value || "[]")); return new Set(Array.isArray(l) ? l.map(String).filter(x => /^\d+$/.test(x)) : []); } catch { return new Set(); } }

/** Reads the list again; answers the ids whose place in the app changed. A failed read keeps what was known. */
export async function loadOld(): Promise<string[]> {
  if (IS_AISHA) return [];
  const row = await findByColumn(REVENUE_TABLE, "client_id", "old_chats").catch(() => undefined);
  if (row === undefined) return [];
  const old = g.__oldChats || new Set<string>(), now = readIds(row?.value);
  g.__oldChats = now;
  return [...new Set([...old, ...now])].filter(id => old.has(id) !== now.has(id));
}
/** They wrote again. */
export async function release(ids: string[]) {
  const s = g.__oldChats; if (!s) return;
  const l = ids.filter(id => s.delete(id)); if (!l.length) return;
  console.log(`[old-chats] back: ${l.join(", ")}`);
  try { const now = readIds((await findByColumn(REVENUE_TABLE, "client_id", "old_chats"))?.value); for (const id of l) now.delete(id); await upsertByClientId(REVENUE_TABLE, "old_chats", { value: JSON.stringify([...now]), updated_by: "server" }); }
  catch (e) { console.log("[old-chats] " + (e instanceof Error ? e.message : e)); }
}
