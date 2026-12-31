import { NextResponse } from "next/server";
import { listCallers } from "@/lib/accounts";
import { rangeFor } from "@/lib/admin-data";
import { getSession, jsonError, privateJsonHeaders, reqHost, sameName } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { addLeads, callersView, dropBatch, known, moveLeads, reopenLead, saveCallSet } from "@/lib/calls";
import { readLeads } from "@/lib/lead-file";
import { loadPayMonths, payButtons } from "@/lib/pay-month";

export const dynamic = "force-dynamic";
export const runtime = "nodejs";
const json = (o: object, status = 200) => NextResponse.json(o, { status, headers: privateJsonHeaders });
async function view(req: Request) { await loadPayMonths(); const q = new URL(req.url).searchParams; return { ...await callersView(rangeFor(q.get("range") || "today", q.get("from") || "", q.get("to") || "")), pm: payButtons() }; }
/** v8.6, admin: all telecallers with their numbers in these dates. */
export async function GET(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  if ((await getSession())?.role !== "master") return jsonError("Admin only", 403);
  try { return json(await view(req)); } catch (e) { console.log("[callers] " + (e instanceof Error ? e.message : e)); return json({ error: "Could not load, try again" }, 502); }
}
/** { read: true, text | file } = only look · { add: true, text | file, app, to: [names] } · { move: from, to: [names], what: "new"|"open", n } · { drop: batch } · { reopen: id } · { set: {script,message,target} } */
export async function POST(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (s?.role !== "master") return jsonError("Admin only", 403);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const b = await req.json().catch(() => ({})), by = s.name || "Admin";
  try {
    const on = await listCallers(), to = (Array.isArray(b.to) ? b.to : []).map((x: unknown) => on.find(n => sameName(n, String(x)))).filter(Boolean) as string[];
    if (Array.isArray(b.to) && to.length !== b.to.length) return jsonError("Choose telecallers whose ID is on");
    if (b.read || b.add) {
      const file = String(b.file || ""), text = String(b.text || "");
      if (file.length > 8_000_000 || text.length > 3_000_000) return jsonError("The list is too big. Send it in two parts");
      let r; try { r = readLeads(text, file ? Buffer.from(file, "base64") : undefined); } catch { return jsonError("This file could not be read. Save it as Excel (.xlsx) or CSV"); }
      if (!r.list.length) return jsonError("No mobile numbers found");
      if (r.list.length > 10000) return jsonError("At most 10,000 numbers at one time");
      if (b.read) { const fresh = await known(r.list); return json({ lines: r.lines, numbers: r.list.length, fresh: fresh.length, old: r.list.length - fresh.length, twice: r.twice, without: r.lines - r.list.length - r.twice, sample: fresh.slice(0, 4) }); }
      const x = await addLeads(r.list, String(b.app || ""), to, by);
      return x.failed ? json({ error: `${x.added} numbers saved, ${x.failed} not. Send the same list again, saved ones are not added twice` }, 502) : json({ ok: true, ...x, view: await view(req) });
    }
    if (b.move !== undefined) { const from = String(b.move || ""), r = await moveLeads(from, to, b.what === "new" ? "new" : "open", Math.max(0, Math.round(Number(b.n) || 0)), by); return json({ ok: true, ...r, view: await view(req) }); }
    if (b.drop) { const r = await dropBatch(String(b.drop), by); return json({ ok: true, ...r, view: await view(req) }); }
    if (b.reopen) { const bad = await reopenLead(String(b.reopen), by); return bad ? jsonError(bad) : json({ ok: true }); }
    if (b.set) { await saveCallSet(b.set, by); return json({ ok: true, view: await view(req) }); }
    return jsonError("Unknown action");
  } catch (e) { console.log("[callers] " + (e instanceof Error ? e.message : e)); return json({ error: "Not saved, try again" }, 502); }
}
