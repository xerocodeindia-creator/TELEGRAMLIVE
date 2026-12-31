import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders, reqHost } from "@/lib/auth";
import { listAccounts } from "@/lib/accounts";
import { IS_AISHA } from "@/lib/brand";
import { SWITCHES, getLate, lateMin, leaveOf, listBreaks, saveLate, saveSwitch, switchList } from "@/lib/breaks";
import { dayKey, dayOff, getDuty, saveDuty } from "@/lib/duty";
import { isOnline, seenOf } from "@/lib/seen";
import { listMembers } from "@/lib/team";

export const dynamic = "force-dynamic";
async function answer(day: string) {
  const now = Date.now(), [d, members, accounts, seen, switches, late, breaks] = await Promise.all([getDuty(), listMembers(), listAccounts().catch(() => []), seenOf(), switchList(), getLate(), listBreaks()]);
  const on = members.filter(m => !accounts.length || accounts.some(a => a.active && a.name.toLowerCase() === m.name.toLowerCase()));
  return { day, today: dayKey(Date.now()), from: d.from, to: d.to, switches, late: late.all, agents: on.map(m => { const s = seen.get(m.name.toLowerCase()), b = day === dayKey(now) ? leaveOf(breaks, m.name, now) : undefined; return { name: m.name, duty: !dayOff(d, day, m.name), late: lateMin(late, m.name), own: m.name.toLowerCase() in late.each, ...(b ? { leave: b.until, note: b.note || "" } : {}), online: !!s && isOnline(s), last: s?.last || 0, phone: s?.phone || "" }; }) };
}
const good = (d: string) => /^20\d\d-\d\d-\d\d$/.test(d);
export async function GET(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  const day = new URL(req.url).searchParams.get("day") || "";
  try { return NextResponse.json(await answer(good(day) ? day : dayKey(Date.now())), { headers: privateJsonHeaders }); }
  catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
/** { day, name, on } one agent on / off that day · { from, to } the times · { late: minutes | null, who } the alarm of everybody (who "") or of one agent, null = the same as everybody · { switch: alarm | fine | chats, on, today } */
export async function POST(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const b = await req.json().catch(() => ({})), today = dayKey(Date.now()), day = good(String(b.day)) ? String(b.day) : today;
  try {
    if (b.switch) {
      const k = SWITCHES.find(x => x === b.switch);
      if (!k || typeof b.on !== "boolean") return jsonError("Bad request");
      await saveSwitch(k, b.on, b.today === true, s.name || "Admin");
      console.log(`[switch] ${k} ${b.on ? "on" : b.today === true ? "off today" : "off"}`);
      return NextResponse.json(await answer(day), { headers: privateJsonHeaders });
    }
    if (b.late !== undefined) {
      const who = String(b.who || "").trim(), m = who ? (await listMembers()).find(x => x.name.toLowerCase() === who.toLowerCase()) : undefined, n = b.late === null ? null : Math.round(Number(b.late));
      if (who && !m) return jsonError("Agent not found");
      if (n === null ? !who : !(n >= (who ? 0 : 1) && n <= 480)) return jsonError("Enter 1 to 480 minutes");
      await saveLate(m?.name || "", n, s.name || "Admin"); console.log(`[late] ${m?.name || "everybody"} ${n === null ? "as everybody" : n + " min"}`);
      return NextResponse.json(await answer(day), { headers: privateJsonHeaders });
    }
    const d = await getDuty(), next = { ...d, days: { ...d.days } };
    if (b.name) {
      if (day < today) return jsonError("A past date cannot be changed");
      const m = (await listMembers()).find(x => x.name.toLowerCase() === String(b.name).trim().toLowerCase());
      if (!m) return jsonError("Agent not found");
      const k = m.name.toLowerCase(), rest = (d.days[day] || []).filter(x => x.toLowerCase() !== k), off = (d.off?.[day] || []).filter(x => x.toLowerCase() !== k);
      if (d.days[day]?.length) next.days[day] = b.on === true ? [...rest, m.name] : rest; // an old list of that day
      next.off = { ...d.off, [day]: b.on === true ? off : [...off, m.name] };
    }
    if (b.from || b.to) { next.from = String(b.from || d.from); next.to = String(b.to || d.to); if (!(next.from < next.to)) return jsonError("The start must be before the end"); }
    await saveDuty(next, s.name || "Admin");
    console.log(`[duty] ${day} ${b.name ? b.name + " " + (b.on === true ? "on" : "off") : next.from + "-" + next.to}`);
    return NextResponse.json(await answer(day), { headers: privateJsonHeaders });
  } catch (e) { return NextResponse.json({ error: "Not saved", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders }); }
}
