import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders, sameName } from "@/lib/auth";
import { n8nConfig, readRows, upsertByClientId, type Row } from "@/lib/n8n";
import { toMillis } from "@/lib/mappers";
import { patchAssigned } from "@/lib/admin-data";
import { noteMoved } from "@/lib/assign-patch";
import { isOld } from "@/lib/old-chats";
import { listMembers, ownerOf } from "@/lib/team";
import { logTransfers } from "@/lib/transfer-log";

export const dynamic = "force-dynamic";

// Ashish Team master admin: give bonus users to team members.
//  { members: ["Rahul","Ashu"], scope: "unassigned" | "active" }  → round robin over bonus users not yet Done / Not interested
//  { from: "Rahul", to: "Ashu" }                                   → move all of Rahul's active users to Ashu
//  { ids: ["123", …], to: "Rahul" }   → v5.0: exactly these users (transfer screen), only still open ones
//  { give: [{ name: "Rahul", n: 20 }] } → v5.0: so many not-given users to each member
//  { clear: true, members?: [...] }                                → take active users back (everyone sees them again)
export async function POST(req: Request) {
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  const b = await req.json().catch(() => ({}));
  const cfg = n8nConfig();
  const t0 = Date.now();
  const rows = await readRows(cfg.tables.clients, { filter: { type: "and", filters: [{ columnName: "bonus_status", condition: "isNotEmpty", value: null }] }, max: 20000 });
  const active = rows.filter(r => /^\d+$/.test(String(r.client_id || "")) && !["done", "not_interested"].includes(String(r.trade_status || "")) && !isOld(r.client_id))
    .sort((a, b2) => toMillis(b2.updatedAt) - toMillis(a.updatedAt));
  const plan: [Row, string][] = [];
  const members: string[] = Array.isArray(b.members) ? b.members.map((x: unknown) => String(x).replace(/\s+/g, " ").trim().slice(0, 40)).filter(Boolean) : [];
  if (Array.isArray(b.ids)) {
    const to = String(b.to || "").trim().slice(0, 40), ids = new Set(b.ids.map(String));
    const known = (await listMembers()).find(m => sameName(m.name, to));
    if (!known) return jsonError("Member not found");
    if (!ids.size || ids.size > 5000) return jsonError("Select chats first");
    for (const r of active) if (ids.has(String(r.client_id)) && !sameName(ownerOf(r), known.name)) plan.push([r, known.name]);
  } else if (Array.isArray(b.give)) {
    const free = active.filter(r => !String(r.assigned_to || "").trim()), list = await listMembers();
    let i = 0;
    for (const g of b.give) {
      const m = list.find(x => sameName(x.name, String(g?.name || ""))), n = Math.max(0, Math.min(5000, Math.floor(Number(g?.n) || 0)));
      if (!m) return jsonError("Member not found: " + String(g?.name || "").slice(0, 40));
      for (let k = 0; k < n && i < free.length; k++) plan.push([free[i++], m.name]);
    }
  } else if (b.from && b.to) {
    const from = String(b.from), to = String(b.to).trim().slice(0, 40);
    for (const r of active) if (sameName(String(r.assigned_to || ""), from)) plan.push([r, to]);
  } else if (b.clear === true) {
    for (const r of active) if (String(r.assigned_to || "") && (!members.length || members.some(m => sameName(m, String(r.assigned_to))))) plan.push([r, ""]);
  } else {
    if (!members.length) return jsonError("Choose at least one member");
    const pool = b.scope === "active" ? active : active.filter(r => !String(r.assigned_to || "").trim());
    pool.forEach((r, i) => plan.push([r, members[i % members.length]]));
  }
  const before = new Map(plan.map(([r]) => [String(r.client_id), ownerOf(r)])); // v6.0: whose chat it was, for the history
  let ok = 0, failed = 0;
  for (let i = 0; i < plan.length; i += 15) {
    await Promise.all(plan.slice(i, i + 15).map(([r, to]) => upsertByClientId(cfg.tables.clients, String(r.client_id), { assigned_to: to }).then(() => ok++, () => failed++)));
  }
  patchAssigned(new Map(plan.map(([r, to]) => [String(r.client_id), to])));
  for (const to of new Set(plan.map(p => p[1]))) noteMoved(plan.filter(p => p[1] === to).map(p => String(p[0].client_id)), to);
  await logTransfers(plan.map(([r, to]) => ({ id: String(r.client_id), name: String(r.first_name || ""), from: before.get(String(r.client_id)) || "", to })), s.name || "Admin").catch(e => console.log("[transfer-log] " + (e instanceof Error ? e.message : e)));
  const counts: Record<string, number> = {};
  for (const [, to] of plan) counts[to || "(nobody)"] = (counts[to || "(nobody)"] || 0) + 1;
  console.log(`[admin-assign] ${plan.length} users ok=${ok} failed=${failed} ${Date.now() - t0} ms ${JSON.stringify(counts)}`);
  return NextResponse.json({ changed: ok, failed, counts }, { headers: privateJsonHeaders });
}
