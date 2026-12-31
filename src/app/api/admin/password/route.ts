import { NextResponse } from "next/server";
import { checkPassword, listAccounts } from "@/lib/accounts";
import { raise } from "@/lib/alerts";
import { getSession, jsonError, privateJsonHeaders, reqHost, sessionValue } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { isMasterPassword, saveMasterPassword } from "@/lib/master";

export const dynamic = "force-dynamic";
const json = (o: object, status = 200) => NextResponse.json(o, { status, headers: privateJsonHeaders });
const wrong: number[] = []; let busy = false;
/** v8.8, admin only: { old, password } changes the admin password. Every other admin login is out at once; this phone gets a new one back. */
export async function POST(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession(), secret = process.env.DASHBOARD_SESSION_SECRET;
  if (!s || s.role !== "master" || !secret) return jsonError("Admin only", 403);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const b = await req.json().catch(() => ({})), old = String(b.old ?? ""), pw = String(b.password ?? ""), now = Date.now();
  while (wrong.length && now - wrong[0] > 10 * 60000) wrong.shift();
  if (wrong.length >= 5) return jsonError("Too many wrong tries. Wait 10 minutes", 429);
  if (busy) return jsonError("Please wait a moment", 409);
  busy = true;
  try {
    if (!(await isMasterPassword(old))) { wrong.push(now); return jsonError("The old password is wrong", 422); }
    if (pw.length < 8) return jsonError("New password: at least 8 characters");
    if (pw.length > 72 || pw !== pw.trim() || /[\u0000-\u001f]/.test(pw)) return jsonError("No space at the start or end, at most 72 characters");
    if (pw === old) return jsonError("Choose a password that is different from the old one");
    // The admin password opens the admin side with any ID, so nobody else may have the same one.
    if (pw === process.env.DASHBOARD_ADMIN_PASSWORD || (await listAccounts()).some(a => checkPassword(pw, a.hash))) return jsonError("Choose another password, this one is not safe");
    const v = await saveMasterPassword(pw, s.name || "Admin"); wrong.length = 0;
    console.log(`[accounts] admin password changed by ${s.name || "Admin"}`);
    await raise("admin-password:" + v, "Admin password changed", "All other phones are logged out of the admin ID.", false).catch(() => undefined);
    return json({ ok: true, at: v, token: sessionValue(secret, "master", s.name, v) });
  } catch { return json({ error: "Not saved, try again" }, 502); }
  finally { busy = false; }
}
