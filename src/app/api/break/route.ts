import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { raise } from "@/lib/alerts";
import { IS_AISHA } from "@/lib/brand";
import { askBreak, breakOf, endBreak } from "@/lib/breaks";
import { dayKey, dutyFor, shift, workDay, works } from "@/lib/duty";
import { waitUntil } from "@vercel/functions";

export const dynamic = "force-dynamic";
/** The agent: { mins } asks to go offline · { end: true } he is back / does not need it. Answers with his duty, as /api/duty does. */
export async function POST(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s) return jsonError("Unauthorized", 401);
  if (s.role !== "member") return jsonError("Agents only", 403);
  const b = await req.json().catch(() => ({})), now = Date.now();
  try {
    if (b.end === true) { const on = await breakOf(s.name, now); await endBreak(s.name, now); if (on?.status === "accepted" && on.until > now) waitUntil(raise("back:" + on.id, `${s.name} is back`, "Came back from leave.", false).catch(() => undefined)); }
    else {
      const mins = Math.round(Number(b.mins)), d = await workDay(now), t = shift(d, now), old = await breakOf(s.name, now);
      if (!(mins >= 5 && mins <= 480)) return jsonError("Choose 5 minutes to 8 hours");
      if (!works(d, dayKey(now), s.name) || now >= t.end) return jsonError("You are not on duty now, no permission is needed");
      if (old?.status === "pending") return jsonError("You have already asked. Wait for the answer", 409);
      if (old?.status === "accepted" && old.until > now) return jsonError("You are already on a break", 409);
      const n = await askBreak(s.name, mins, now);
      waitUntil(raise("break:" + n.id, `${s.name} wants to go offline`, `For ${mins < 60 ? mins + " minutes" : Math.floor(mins / 60) + " h" + (mins % 60 ? " " + (mins % 60) + " min" : "")}. Open the app to accept or reject.`, false).catch(() => undefined));
      console.log(`[break] ${s.name} asks ${mins} min`);
    }
    return NextResponse.json({ name: s.name, now, ...(await dutyFor(s.name)) }, { headers: privateJsonHeaders });
  } catch (e) { return NextResponse.json({ error: "Not saved", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders }); }
}
