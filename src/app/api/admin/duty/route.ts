import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders, reqHost } from "@/lib/auth";
import { listAccounts } from "@/lib/accounts";
import { IS_AISHA } from "@/lib/brand";
import { dayKey, getDuty, saveDuty, works } from "@/lib/duty";
import { isOnline, seenOf } from "@/lib/seen";
import { listMembers } from "@/lib/team";

export const dynamic = "force-dynamic";
async function answer(day: string) {
  const [d, members, accounts, seen] = await Promise.all([getDuty(), listMembers(), listAccounts().catch(() => []), seenOf()]);
  const on = members.filter(m => !accounts.length || accounts.some(a => a.active && a.name.toLowerCase() === m.name.toLowerCase()));
  return { day, today: dayKey(Date.now()), from: d.from, to: d.to, agents: on.map(m => { const s = seen.get(m.name.toLowerCase()); return { name: m.name, duty: works(d, day, m.name), online: !!s && isOnline(s), last: s?.last || 0, phone: s?.phone || "" }; }) };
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
/** { day, name, on } one agent on / off that day · { from, to } the times */
export async function POST(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const b = await req.json().catch(() => ({})), today = dayKey(Date.now()), day = good(String(b.day)) ? String(b.day) : today;
  try {
    const d = await getDuty(), next = { ...d, days: { ...d.days } };
    if (b.name) {
      if (day < today) return jsonError("Purani date nahi badal sakte");
      const m = (await listMembers()).find(x => x.name.toLowerCase() === String(b.name).trim().toLowerCase());
      if (!m) return jsonError("Ye agent nahi mila");
      const rest = (d.days[day] || []).filter(x => x.toLowerCase() !== m.name.toLowerCase());
      next.days[day] = b.on === true ? [...rest, m.name] : rest;
    }
    if (b.from || b.to) { next.from = String(b.from || d.from); next.to = String(b.to || d.to); if (!(next.from < next.to)) return jsonError("Shuru ka time khatam ke time se pehle rakho"); }
    await saveDuty(next, s.name || "Admin");
    console.log(`[duty] ${day} ${b.name ? b.name + " " + (b.on === true ? "on" : "off") : next.from + "-" + next.to}`);
    return NextResponse.json(await answer(day), { headers: privateJsonHeaders });
  } catch (e) { return NextResponse.json({ error: "Not saved", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders }); }
}
