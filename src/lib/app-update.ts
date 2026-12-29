import crypto from "node:crypto";
import { listRows } from "@/lib/n8n";
import { REVENUE_TABLE } from "@/lib/revenue";

// ASHISH TEAM v6.5 (25 Dec 2026): the newest app version, so the app can offer "Update". A release adds one row to the settings table:
// client_id "app_update", value {code, name, drive, sha, size, notes:[…]}. The highest code wins; no server restart is needed.
export type AppUpdate = { code: number; name: string; drive: string; sha: string; size: number; notes: string[]; only?: "admin" };
const g = globalThis as unknown as { __upd?: { at: number; all: AppUpdate[] }; __updFile?: { sha: string; data: Promise<Buffer> } };

export function cleanUpdate(raw: unknown): AppUpdate | null {
  let v: any; try { v = JSON.parse(String(raw)); } catch { return null; }
  const code = Number(v?.code), size = Number(v?.size), drive = String(v?.drive || ""), sha = String(v?.sha || "").toLowerCase();
  if (!Number.isInteger(code) || code < 1 || !(size > 0 && size < 60e6) || !/^[\w-]{20,60}$/.test(drive) || !/^[0-9a-f]{64}$/.test(sha)) return null;
  return { code, size, drive, sha, name: String(v.name || code).slice(0, 12), notes: (Array.isArray(v.notes) ? v.notes : []).map((x: unknown) => String(x).slice(0, 120)).slice(0, 6), ...(v.only === "admin" ? { only: "admin" as const } : {}) };
}
/** v7.9: a version with only: "admin" is offered to the admin's phones and to nobody else. */
export async function latestUpdate(admin = false): Promise<AppUpdate | null> {
  const pick = (l: AppUpdate[]) => l.find(x => admin || !x.only) || null;
  if (g.__upd && Date.now() - g.__upd.at < 60000) return pick(g.__upd.all);
  const { rows } = await listRows(REVENUE_TABLE, { limit: 100, sortBy: "createdAt:desc", filter: { type: "and", filters: [{ columnName: "client_id", condition: "eq", value: "app_update" }] } });
  const all = rows.filter(r => r.client_id === "app_update").map(r => cleanUpdate(r.value)).filter((x): x is AppUpdate => !!x).sort((a, b) => b.code - a.code);
  g.__upd = { at: Date.now(), all };
  return pick(all);
}
/** The file itself, read once and only handed out when it is exactly the released one. */
export async function updateFile(u: AppUpdate): Promise<Buffer> {
  if (g.__updFile?.sha === u.sha) return g.__updFile.data;
  const data = (async () => {
    const r = await fetch(`https://drive.usercontent.google.com/download?id=${u.drive}&export=download&confirm=t`, { cache: "no-store", signal: AbortSignal.timeout(60000) });
    const b = Buffer.from(await r.arrayBuffer());
    if (!r.ok || crypto.createHash("sha256").update(b).digest("hex") !== u.sha) throw new Error("The update file is not ready");
    return b;
  })();
  g.__updFile = { sha: u.sha, data };
  data.catch(() => { if (g.__updFile?.data === data) g.__updFile = undefined; });
  return data;
}
