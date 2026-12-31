import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders , reqHost } from "@/lib/auth";
import { forgetMembers } from "@/lib/team";
import { latestUpdate } from "@/lib/app-update";
import { adminView } from "@/lib/admin-view";
import { rangeFor } from "@/lib/admin-data";
import { IS_AISHA } from "@/lib/brand";
import { dropFromDuty } from "@/lib/duty";
import { moveOpen } from "@/lib/member-delete";
import { isTraining } from "@/lib/training-name";
import { masterVersion } from "@/lib/master";
import { moveLeads, openLeads } from "@/lib/calls";
import { type Kind, ACCOUNTS_ON, DELETE_CODE, removeAccount, listAccounts, saveAccount, hashPassword, normId, validId, freeId, newPassword } from "@/lib/accounts";

export const dynamic = "force-dynamic";

// Ashish Team (2 Dec 2026), master admin only: team member IDs.
// GET → { accounts: [{ id, name, active }] }   (passwords are never sent)
// POST { action: "create", id, name, password } | { action: "password", id, password } | { action: "disable"|"enable", id }
// v7.3 (27 Dec 2026): { action: "delete", id, code, to } → his open users go to `to` (a member with an active ID, "" = to nobody), then the ID is gone.
type Acc = { id: string; name: string; active: boolean; kind: Kind };
const shape = (list: Acc[]) => list.map(a => ({ id: a.id, name: a.name, active: a.active, kind: a.kind }));
/** Open users per member, the same number as on the home page. */
async function withOpen(list: Acc[]) {
  const l = shape(list);
  if (IS_AISHA) return l;
  const m = await Promise.race([adminView(rangeFor("today")).then(v => v.body.members, () => null), new Promise<null>(r => setTimeout(() => r(null), 3000))]); // right after a start the numbers are not ready yet
  const calls = new Map(await Promise.all(l.filter(a => a.kind === "caller").map(async a => [a.id, await openLeads(a.name).catch(() => 0)] as const)));
  return m ? l.map(a => ({ ...a, open: a.kind === "caller" ? calls.get(a.id) || 0 : m.find(x => x.name.toLowerCase() === a.name.toLowerCase())?.openAll || 0 })) : l;
}
export async function GET() {
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  if (!ACCOUNTS_ON) return jsonError("Not available", 404);
  const list = await listAccounts(true);
  return NextResponse.json({ accounts: await withOpen(list), ...(IS_AISHA ? {} : { admin: { name: s.name || "Admin", at: await masterVersion() } }) }, { headers: privateJsonHeaders });
}

export async function POST(req: Request) {
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  if (!ACCOUNTS_ON) return jsonError("Not available", 404);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const b = await req.json().catch(() => ({}));
  const action = String(b.action || "");
  if (action === "delete") return remove(b, s.name || "Admin");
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
      const caller = !IS_AISHA && b.kind === "caller";
      if (caller && isTraining(name)) return jsonError("The training ID works only for trade");
      await saveAccount(id, { name, pass_hash: hashPassword(pw), active: "1", ...(IS_AISHA ? {} : { kind: caller ? "caller" as const : "trade" as const }) }, by);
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
    return NextResponse.json({ ok: true, login, accounts: await withOpen(fresh) }, { headers: privateJsonHeaders });
  } catch (e) {
    return NextResponse.json({ error: "Not saved", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders });
  }
}

let busy = false;
async function remove(b: any, by: string) {
  if (IS_AISHA) return jsonError("Not available", 404);
  if (String(b.code ?? "") !== DELETE_CODE) return jsonError("Wrong password", 422);
  if (busy) return jsonError("Another ID is being deleted. Try again in a moment", 409);
  busy = true;
  try {
    const list = await listAccounts(true), a = list.find(x => x.id === normId(b.id)), want = String(b.to || "").trim();
    if (!a) return jsonError("ID not found", 404);
    const to = want ? list.find(x => x.id !== a.id && x.active && x.kind === a.kind && !isTraining(x.name) && x.name.toLowerCase() === want.toLowerCase()) : undefined;
    if (want && !to) return jsonError("Choose another agent for the users");
    if (a.kind === "trade" && !isTraining(a.name) && !list.some(x => x.id !== a.id && x.kind === "trade" && !isTraining(x.name))) return jsonError("This is the only ID of the team. Make another one first");
    // Off first: from now on he can answer nobody, so no user is taken in between.
    if (a.active) await saveAccount(a.id, { active: "0" }, by);
    const r = isTraining(a.name) ? { moved: 0, failed: 0 } : a.kind === "caller" ? await moveLeads(a.name, to ? [to.name] : [], "open", 0, by) : await moveOpen(a.name, to?.name || "", by);
    if (r.failed) return jsonError(`${r.failed} users could not be moved. The ID is off, press Delete again`, 502);
    await dropFromDuty(a.name, by);
    await removeAccount(a.id, by);
    forgetMembers();
    console.log(`[accounts] delete ${a.id} by ${by}, ${r.moved} users to ${to?.name || "(nobody)"}`);
    return NextResponse.json({ ok: true, moved: r.moved, to: to?.name || "", accounts: await withOpen(await listAccounts(true)) }, { headers: privateJsonHeaders });
  } catch (e) { return NextResponse.json({ error: "Not deleted. Try again", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders }); }
  finally { busy = false; }
}
