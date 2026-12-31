import crypto from "node:crypto";
import { checkPassword, hashPassword } from "@/lib/accounts";
import { IS_AISHA } from "@/lib/brand";
import { listRows, upsertByClientId } from "@/lib/n8n";
import { REVENUE_TABLE } from "@/lib/revenue";

// Ashish Team v8.8 (1 Jan 2027): the admin changes his own password in the app. Until he does, the password of the server setting
// AAROHI_MASTER_PASSWORD counts. After that only the new one (kept as a scrypt hash). `env` remembers which server setting was replaced: when
// that setting is changed on the server later (forgotten password), it counts again and the saved one is dead.
type Kept = { hash: string; at: number; env: string };
const g = globalThis as unknown as { __master?: { v: Kept | null }; __masterLoad?: Promise<Kept | null> };
const env = () => process.env.AAROHI_MASTER_PASSWORD || "";
const mark = () => crypto.createHmac("sha256", process.env.DASHBOARD_SESSION_SECRET || "").update("master:" + env()).digest("base64url").slice(0, 24);
const same = (a: string, b: string) => { const x = crypto.createHash("sha256").update(a).digest(), y = crypto.createHash("sha256").update(b).digest(); return crypto.timingSafeEqual(x, y); };

async function kept(): Promise<Kept | null> {
  if (IS_AISHA) return null;
  if (!g.__master) await (g.__masterLoad ||= (async () => {
    for (let i = 0; ; i++) try {
      const { rows } = await listRows(REVENUE_TABLE, { limit: 5, filter: { type: "and", filters: [{ columnName: "client_id", condition: "eq", value: "admin_login" }] } });
      const r = rows.find(x => String(x.client_id) === "admin_login"), v = r ? JSON.parse(String(r.value)) : null;
      g.__master = { v: v?.hash && v?.at ? { hash: String(v.hash), at: Number(v.at), env: String(v.env || "") } : null }; return g.__master.v;
    } catch (e) { if (i >= 2) throw e; await new Promise(x => setTimeout(x, 600 * (i + 1))); }
  })().finally(() => { g.__masterLoad = undefined; }));
  const v = g.__master!.v; return v && v.env === mark() ? v : null;
}
/** Goes into every admin login: after a change all older admin logins are out. */
export async function masterVersion(): Promise<number> { return (await kept())?.at || 0; }
export async function isMasterPassword(given: string): Promise<boolean> {
  if (!env() || !given) return false; const k = await kept(); return k ? checkPassword(given, k.hash) : same(env(), given);
}
export async function saveMasterPassword(pw: string, by: string): Promise<number> {
  const v: Kept = { hash: hashPassword(pw), at: Date.now(), env: mark() };
  await upsertByClientId(REVENUE_TABLE, "admin_login", { value: JSON.stringify(v), updated_by: by.slice(0, 40) }); g.__master = { v }; return v.at;
}
