import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders , reqHost } from "@/lib/auth";
import { forgetMembers } from "@/lib/team";
import { latestUpdate } from "@/lib/app-update";
import { ACCOUNTS_ON, listAccounts, saveAccount, hashPassword, normId, validId, freeId, newPassword } from "@/lib/accounts";

export const dynamic = "force-dynamic";

// Ashish Team (2 Dec 2026), master admin only: team member IDs.
// GET → { accounts: [{ id, name, active }] }   (passwords are never sent)
// POST { action: "create", id, name, password } | { action: "password", id, password } | { action: "disable"|"enable", id }
export async function GET() {
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  if (!ACCOUNTS_ON) return jsonError("Not available", 404);
  const list = await listAccounts(true);
  return NextResponse.json({ accounts: list.map(a => ({ id: a.id, name: a.name, active: a.active })) }, { headers: privateJsonHeaders });
}

export async function POST(req: Request) {
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  if (!ACCOUNTS_ON) return jsonError("Not available", 404);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const b = await req.json().catch(() => ({}));
  const action = String(b.action || "");
  let id = normId(b.id).replace(/\s+/g, ""); // v7.1: "Training 1" becomes training1 instead of an error
  let pw = String(b.password ?? "");
  const name = String(b.name || "").replace(/\s+/g, " ").trim().slice(0, 40);
  const by = s.name || "Admin";
  const list = await listAccounts(true);
  if (action === "create" && !id && name) id = freeId(name, list.map(a => a.id));
  if (!validId(id)) return jsonError("ID: 3–30 letters / numbers, only . _ - @ allowed (no spaces)");
  const existing = list.find(a => a.id === id);
  const made = !pw && (action === "create" || action === "password");
  if (made) pw = newPassword();
  try {
    if (action === "create") {
      if (existing) return jsonError("This ID already exists");
      if (!name) return jsonError("Write the member's name");
      if (list.some(a => a.name.toLowerCase() === name.toLowerCase())) return jsonError("A member with this name already has an ID");
      if (pw.length < 6) return jsonError("Password: at least 6 characters");
      await saveAccount(id, { name, pass_hash: hashPassword(pw), active: "1" }, by);
    } else if (action === "password") {
      if (!existing) return jsonError("ID not found", 404);
      if (pw.length < 6) return jsonError("Password: at least 6 characters");
      await saveAccount(id, { pass_hash: hashPassword(pw) }, by);
    } else if (action === "disable" || action === "enable") {
      if (!existing) return jsonError("ID not found", 404);
      await saveAccount(id, { active: action === "enable" ? "1" : "0" }, by);
    } else return jsonError("Unknown action");
    console.log(`[accounts] ${action} ${id} by ${by}`);
    forgetMembers();
    const fresh = await listAccounts(true);
    // Only the admin who made it sees the password, once; the table has the hash.
    const login = action === "create" || action === "password" ? { id, name: name || existing?.name || id, password: pw, link: await latestUpdate().then(u => u?.drive ? `https://drive.google.com/file/d/${u.drive}/view` : "").catch(() => "") } : undefined;
    return NextResponse.json({ ok: true, login, accounts: fresh.map(a => ({ id: a.id, name: a.name, active: a.active })) }, { headers: privateJsonHeaders });
  } catch (e) {
    return NextResponse.json({ error: "Not saved", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders });
  }
}
