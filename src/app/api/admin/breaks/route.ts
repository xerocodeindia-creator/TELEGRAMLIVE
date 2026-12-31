import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders, reqHost } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { allowedTill, answerBreak, decideAway, endBreak, getLate, getRules, giveBreak, lateMin, leaveOf, listBreaks, recentAways, saveRules } from "@/lib/breaks";
import { dayKey, shift, workDay } from "@/lib/duty";
import { isOnline, seenOf } from "@/lib/seen";
import { listMembers } from "@/lib/team";
import { addFine } from "@/lib/earn";

export const dynamic = "force-dynamic";
async function answer() {
  const [breaks, aways, rules] = await Promise.all([listBreaks(), recentAways(), getRules()]);
  const now = Date.now(), leave = breaks.filter(b => b.status === "accepted" && b.until > now).map(b => ({ id: b.id, name: b.name, until: b.until, note: b.note || "" }));
  return { now, breaks: [...breaks].reverse(), aways, rules, leave, off: await gone(now).catch(() => []) };
}
/** Who works now and is away without asking, for longer than his alarm allows. */
async function gone(now: number) {
  const [d, seen, breaks, late] = await Promise.all([workDay(now), seenOf(), listBreaks(now), getLate()]), { start, end } = shift(d, now), out: { name: string; since: number }[] = [];
  if (now < start || now >= end) return out;
  for (const name of d.days[dayKey(now)] || []) {
    const s = seen.get(name.toLowerCase()), since = Math.max(start, s?.last || 0, allowedTill(breaks, name));
    if ((s && isOnline(s, now)) || leaveOf(breaks, name, now) || now - since < (lateMin(late, name) || late.all) * 60000) continue;
    out.push({ name, since });
  }
  return out;
}
async function master() { const s = await getSession(); return s && s.role === "master" ? s : null; }
export async function GET() {
  if (IS_AISHA) return jsonError("Not available", 404);
  if (!(await master())) return jsonError("Admin only", 403);
  try { return NextResponse.json(await answer(), { headers: privateJsonHeaders }); }
  catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
/** { leave: name, mins | until (HH:mm today) | day: true, note } the admin sends him offline or changes the time · { back: name } · { break: id, accept } · { away: id, apply } · { rules } */
export async function POST(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await master();
  if (!s) return jsonError("Admin only", 403);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const b = await req.json().catch(() => ({})), by = s.name || "Admin";
  try {
    if (b.rules) await saveRules(b.rules, by);
    else if (b.leave) {
      const m = (await listMembers()).find(x => x.name.toLowerCase() === String(b.leave).trim().toLowerCase()), now = Date.now(), day = Date.parse(dayKey(now) + "T00:00:00+05:30"), hm = /^([01]\d|2[0-3]):([0-5]\d)$/.exec(String(b.until || ""));
      if (!m) return jsonError("Agent not found");
      const old = leaveOf(await listBreaks(now), m.name, now), mins = Math.round(Number(b.mins)), last = day + 86400000 - 60000;
      const until = b.day === true ? last : hm ? day + (+hm[1] * 60 + +hm[2]) * 60000 : mins >= 1 && mins <= 1440 ? (b.more === true && old ? old.until : now) + mins * 60000 : 0;
      if (until <= now) return jsonError(hm ? "This time is already over" : "Choose the minutes");
      await giveBreak(m.name, Math.min(until, last), b.note === undefined ? old?.note || "" : String(b.note).replace(/\s+/g, " ").trim(), by, now); console.log(`[leave] ${m.name} till ${new Date(until).toISOString()}`);
    }
    else if (b.back) { await endBreak(String(b.back)); console.log(`[leave] ${b.back} back, by the admin`); }
    else if (b.break) { const x = await answerBreak(String(b.break), b.accept === true, by); if (!x) return jsonError("This request is not open any more", 409); console.log(`[break] ${x.name} ${x.status} ${x.mins} min`); }
    else if (b.away) { const x = await decideAway(String(b.away), b.apply === true, by); if (!x) return jsonError("Already decided", 409); if (x.status === "applied") await addFine(x, by); console.log(`[fine] ${x.name} ${x.status} ${x.amount}`); }
    else return jsonError("Bad request");
    return NextResponse.json(await answer(), { headers: privateJsonHeaders });
  } catch (e) { return NextResponse.json({ error: "Not saved", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders }); }
}
