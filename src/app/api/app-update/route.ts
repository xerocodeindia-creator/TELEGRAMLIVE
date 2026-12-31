import { NextResponse } from "next/server";
import { trainee, getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { latestUpdate, updateFile } from "@/lib/app-update";

export const dynamic = "force-dynamic";
// ASHISH TEAM app, everybody logged in. GET → {code, name, notes, size, sha} ({code:0} = none). GET ?file=<code> → the APK.
export async function GET(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession(true);
  if (!s && !(await trainee())) return jsonError("Unauthorized", 401);
  try {
    const u = await latestUpdate(s?.role === "master"), file = new URL(req.url).searchParams.get("file");
    if (file === null) return NextResponse.json(u ? { code: u.code, name: u.name, notes: u.notes, size: u.size, sha: u.sha } : { code: 0 }, { headers: privateJsonHeaders });
    if (!u || String(u.code) !== file) return jsonError("This version is not available any more", 404);
    const b = await updateFile(u);
    return new Response(new Uint8Array(b), { headers: { "Content-Type": "application/vnd.android.package-archive", "Content-Length": String(b.length), "Cache-Control": "no-store" } });
  } catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
