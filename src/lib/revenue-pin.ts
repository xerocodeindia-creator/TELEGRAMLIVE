import crypto from "node:crypto";
import { findByColumn, upsertByClientId } from "@/lib/n8n";
import { REVENUE_TABLE } from "@/lib/revenue";

// Ashish Team v4.0 (25 Dec 2026): the Revenue screen in the app asks for its own password every time.
// Only a salted hash is kept (n8n table aarohi_revenue_settings, client_id "pin"); the password itself is nowhere in the code.
const TRIES = 5, LOCK_MS = 10 * 60 * 1000, TOKEN_MS = 30 * 60 * 1000;
let wrong = 0, lockedUntil = 0;

const hash = (pin: string, salt: string) => crypto.scryptSync(pin, "revenue:" + salt, 32).toString("hex");
const same = (a: string, b: string) => { const x = Buffer.from(a), y = Buffer.from(b); return x.length === y.length && crypto.timingSafeEqual(x, y); };
const sign = (v: string) => crypto.createHmac("sha256", process.env.DASHBOARD_SESSION_SECRET || "").update("revenue:" + v).digest("base64url");
export const goodPin = (p: string) => /^\d{6}$/.test(p);

/** "" = right password, otherwise the message to show. */
export async function checkPin(pin: string): Promise<string> {
  if (Date.now() < lockedUntil) return `Too many wrong tries. Try again in ${Math.ceil((lockedUntil - Date.now()) / 60000)} min`;
  const row = await findByColumn(REVENUE_TABLE, "client_id", "pin");
  let v: { salt?: string; hash?: string } = {};
  try { v = JSON.parse(String(row?.value || "{}")); } catch {}
  if (!v.salt || !v.hash) return "Revenue password is not set";
  if (Date.now() < lockedUntil) return "Too many wrong tries. Try again later";
  if (goodPin(pin) && same(hash(pin, v.salt), v.hash)) { wrong = 0; return ""; }
  if (++wrong >= TRIES) { wrong = 0; lockedUntil = Date.now() + LOCK_MS; return "Too many wrong tries. Try again in 10 min"; }
  return `Wrong password. ${TRIES - wrong} ${TRIES - wrong === 1 ? "try" : "tries"} left`;
}
export async function savePin(pin: string, by: string) {
  const salt = crypto.randomBytes(16).toString("hex");
  await upsertByClientId(REVENUE_TABLE, "pin", { value: JSON.stringify({ salt, hash: hash(pin, salt) }), updated_by: by });
}
export function makeRevenueToken() { const p = String(Date.now() + TOKEN_MS); return p + "." + sign(p); }
export function goodRevenueToken(t: string) {
  const [p, s] = String(t || "").split(".");
  return !!p && !!s && !!process.env.DASHBOARD_SESSION_SECRET && same(s, sign(p)) && Number(p) > Date.now();
}
