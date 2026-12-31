import { NextResponse } from "next/server";
import { cookies, headers } from "next/headers";
import crypto from "node:crypto";
import { masterVersion } from "@/lib/master";
import { memberAllowed } from "@/lib/accounts";
import { touchSeen } from "@/lib/seen";
import { isTraining } from "@/lib/training-name";

const COOKIE = "aarohi_admin_session";
const b64 = (s: string) => Buffer.from(s).toString("base64url");
function sign(value: string, secret: string) { return crypto.createHmac("sha256", secret).update(value).digest("base64url"); }
/** A new login. v: which admin password it was made with. */
export function sessionValue(secret: string, role = "web", name = "", v = 0) {
  const p = b64(JSON.stringify({ exp: Date.now() + 8 * 60 * 60 * 1000, n: crypto.randomBytes(18).toString("hex"), role, name, ...(v ? { v } : {}) }));
  return p + "." + sign(p, secret);
}
export async function requireAdmin() {
  const p = await payload();
  // 26 Dec 2026: a practice login is no login for the real routes. Only lib/training.ts answers it.
  // 1 Jan 2027: a telecaller sees nothing of the Telegram clients. Only routes that ask for him with getSession(true) know him.
  return !!p && p.role !== "caller" && !(p.role === "member" && isTraining(String(p.name || "")));
}
/** The name of a practice login, "" = none. */
export async function trainee(): Promise<{ name: string; key: string } | null> {
  const p = await payload();
  // Each login practises on its own, so one training ID is enough for everybody.
  return p && p.role === "member" && isTraining(String(p.name || "")) ? { name: String(p.name).trim().slice(0, 40), key: ((await cookies()).get(COOKIE)?.value || "").slice(-43) } : null;
}
async function payload(): Promise<any> {
  const secret = process.env.DASHBOARD_SESSION_SECRET;
  const password = process.env.DASHBOARD_ADMIN_PASSWORD;
  const token = (await cookies()).get(COOKIE)?.value || "";
  if (!secret || !password || !token) return false;
  const dot = token.indexOf(".");
  if (dot < 1) return false;
  const body = token.slice(0, dot), sig = token.slice(dot + 1);
  const expected = sign(body, secret);
  const a = Buffer.from(sig), b = Buffer.from(expected);
  if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) return false;
  let p: any;
  try { p = JSON.parse(Buffer.from(body,"base64url").toString()); } catch { return false; }
  if (!(p.exp > Date.now())) return false;
  // Ashish Team (2 Dec 2026): a member whose ID the admin disabled / never made (once IDs exist) is logged out.
  if (p.role === "member" && !(await memberAllowed(String(p.name || "")))) return false;
  if (p.role === "master" && (Number(p.v) || 0) !== await masterVersion()) return false; // v8.8: made with an older admin password
  if (p.role === "caller" && !(await memberAllowed(String(p.name || ""), "caller"))) return false;
  return p;
}
/** Who is logged in (27 Nov 2026). role: "master" (Ashish Team admin password), "member" (team app login with a name),
 *  "web" (website dashboard / old app sessions without a name). Only Aarohi uses master/member. */
export type Session = { role: "master" | "member" | "web"; name: string; caller?: boolean };
/** callers: true = a telecaller is welcome here too (his own profile, earnings, calls). He then counts as a member. */
export async function getSession(callers = false): Promise<Session | null> {
  if (callers) { const p = await payload(); if (p && p.role === "caller") return String(p.name || "").trim() ? { role: "member", name: String(p.name).trim().slice(0, 40), caller: true } : null; }
  if (!(await requireAdmin())) return null;
  const token = (await cookies()).get(COOKIE)?.value || "";
  try {
    const p = JSON.parse(Buffer.from(token.slice(0, token.indexOf(".")), "base64url").toString());
    const role = p.role === "master" ? "master" : p.role === "member" && String(p.name || "").trim() ? "member" : "web";
    const name = String(p.name || "").trim().slice(0, 40);
    // A check in the background (alarm) is not a person in the app.
    if (role === "member" && !(await headers()).get("x-background")) touchSeen(name); // v6.1: online / last seen for the admin
    return { role, name };
  } catch { return { role: "web", name: "" }; }
}
export async function requireMaster() { const s = await getSession(); return !!s && s.role === "master"; }
export const sameName = (a: string, b: string) => a.trim().toLowerCase() === b.trim().toLowerCase();

export function jsonError(message: string, status = 400) {
  return NextResponse.json({ error: message }, { status, headers: { "Cache-Control": "no-store" } });
}
export const privateJsonHeaders = { "Cache-Control": "no-store", "Vary": "Cookie" };
/** 8 Dec 2026: host the browser used (behind Traefik / nginx proxy on the VPS req.url has the container host). */
export function reqHost(req: Request) {
  return (req.headers.get("x-forwarded-host") || req.headers.get("host") || new URL(req.url).host).split(",")[0].trim().toLowerCase();
}
