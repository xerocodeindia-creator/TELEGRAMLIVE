import { findByColumn, upsertByClientId } from "@/lib/n8n";
import { REVENUE_TABLE } from "@/lib/revenue";

// ASHISH TEAM v7.3 (27 Dec 2026): the heart button on a member card. The agent sees it once in his app. Only the last praise of each agent is kept.
// v8.0 (29 Dec 2026): with his own words, and "notify" (come online) next to it. An app from before v8.0 shows its own text for a praise.
export type Praise = { t: number; by: string; text?: string };
export type Kind = "praise" | "notify";
const g = globalThis as unknown as { __praise?: Record<string, Praise>; __praiseLoad?: Promise<Record<string, Praise>>; __noteQ?: Promise<unknown> };
const key = (n: string) => n.replace(/\s+/g, " ").trim().toLowerCase();
async function all(): Promise<Record<string, Praise>> {
  if (g.__praise) return g.__praise;
  return (g.__praiseLoad ||= findByColumn(REVENUE_TABLE, "client_id", "praise").then(r => { let v: any = {}; try { v = r ? JSON.parse(String(r.value)) : {}; } catch {} return (g.__praise = v && typeof v === "object" ? v : {}); }).finally(() => { g.__praiseLoad = undefined; }));
}
/** What the agent reads: one line, no longer than a notification shows. */
export const cleanText = (x: unknown) => String(x ?? "").replace(/\s+/g, " ").trim().slice(0, 200);
export async function praise(name: string, by: string, text = "", kind: Kind = "praise") {
  const run = () => write(name, by, text, kind), p = (g.__noteQ || Promise.resolve()).then(run, run); // one after the other: "notify all" must not lose one
  g.__noteQ = p.catch(() => undefined);
  return p;
}
async function write(name: string, by: string, text: string, kind: Kind) {
  const day = Date.now() - 86400000, m: Record<string, Praise> = {};
  for (const [k, p] of Object.entries(await all())) if (p?.t > day) m[k] = p;
  m[(kind === "notify" ? "notify:" : "") + key(name)] = { t: Date.now(), by: by.slice(0, 40), ...(text ? { text } : {}) };
  await upsertByClientId(REVENUE_TABLE, "praise", { value: JSON.stringify(m), updated_by: by });
  g.__praise = m;
}
export async function praiseOf(name: string, kind: Kind = "praise"): Promise<Praise | undefined> { const p = (await all())[(kind === "notify" ? "notify:" : "") + key(name)]; return p && Date.now() - p.t < 86400000 ? p : undefined; }
