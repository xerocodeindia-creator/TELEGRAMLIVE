import { findByColumn, upsertByClientId } from "@/lib/n8n";
import { REVENUE_TABLE } from "@/lib/revenue";

// ASHISH TEAM v7.3 (27 Dec 2026): the heart button on a member card. The agent sees it once in his app. Only the last praise of each agent is kept.
export type Praise = { t: number; by: string };
const g = globalThis as unknown as { __praise?: Record<string, Praise>; __praiseLoad?: Promise<Record<string, Praise>> };
const key = (n: string) => n.replace(/\s+/g, " ").trim().toLowerCase();
async function all(): Promise<Record<string, Praise>> {
  if (g.__praise) return g.__praise;
  return (g.__praiseLoad ||= findByColumn(REVENUE_TABLE, "client_id", "praise").then(r => { let v: any = {}; try { v = r ? JSON.parse(String(r.value)) : {}; } catch {} return (g.__praise = v && typeof v === "object" ? v : {}); }).finally(() => { g.__praiseLoad = undefined; }));
}
export async function praise(name: string, by: string) {
  const day = Date.now() - 86400000, m: Record<string, Praise> = {};
  for (const [k, p] of Object.entries(await all())) if (p?.t > day) m[k] = p;
  m[key(name)] = { t: Date.now(), by: by.slice(0, 40) };
  await upsertByClientId(REVENUE_TABLE, "praise", { value: JSON.stringify(m), updated_by: by });
  g.__praise = m;
}
export async function praiseOf(name: string): Promise<Praise | undefined> { const p = (await all())[key(name)]; return p && Date.now() - p.t < 86400000 ? p : undefined; }
