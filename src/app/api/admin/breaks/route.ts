import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders, reqHost } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { answerBreak, decideAway, getRules, listBreaks, recentAways, saveRules } from "@/lib/breaks";
import { addFine } from "@/lib/earn";

export const dynamic = "force-dynamic";
async function answer() {
  const [breaks, aways, rules] = await Promise.all([listBreaks(), recentAways(), getRules()]);
  return { now: Date.now(), breaks: [...breaks].reverse(), aways, rules };
}
async function master() { const s = await getSession(); return s && s.role === "master" ? s : null; }
export async function GET() {
  if (IS_AISHA) return jsonError("Not available", 404);
  if (!(await master())) return jsonError("Admin only", 403);
  try { return NextResponse.json(await answer(), { headers: privateJsonHeaders }); }
  catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
/** { break: id, accept } · { away: id, apply } · { rules } */
export async function POST(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await master();
  if (!s) return jsonError("Admin only", 403);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const b = await req.json().catch(() => ({})), by = s.name || "Admin";
  try {
    if (b.rules) await saveRules(b.rules, by);
    else if (b.break) { const x = await answerBreak(String(b.break), b.accept === true, by); if (!x) return jsonError("This request is not open any more", 409); console.log(`[break] ${x.name} ${x.status} ${x.mins} min`); }
    else if (b.away) { const x = await decideAway(String(b.away), b.apply === true, by); if (!x) return jsonError("Already decided", 409); if (x.status === "applied") await addFine(x, by); console.log(`[fine] ${x.name} ${x.status} ${x.amount}`); }
    else return jsonError("Bad request");
    return NextResponse.json(await answer(), { headers: privateJsonHeaders });
  } catch (e) { return NextResponse.json({ error: "Not saved", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders }); }
}
