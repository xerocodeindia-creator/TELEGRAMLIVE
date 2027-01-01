import { NextResponse } from "next/server";
import { readShot } from "@/lib/done-check";
import { asAnalysis, readAccount } from "@/lib/account-read";

// 1 Jan 2027: the bot (n8n) asks what account screen a client's photo shows. No login: the caller must know the Telegram file id of a photo
// sent to this bot, which cannot be guessed, and gets back only the name of the screen, never the photo or its text.
let on = 0;
export const dynamic = "force-dynamic";
export async function POST(req: Request) {
  const b = await req.json().catch(() => null) as { file_id?: unknown } | null, id = typeof b?.file_id === "string" ? b.file_id : "";
  if (!/^[A-Za-z0-9_-]{40,140}$/.test(id)) return NextResponse.json({ ok: false }, { status: 400 });
  if (on >= 8) return NextResponse.json({ ok: false, busy: true });
  on++; const t0 = Date.now();
  try {
    const s = await readShot(id, x => readAccount(x), x => !!x.app || x.rejected);
    console.log(`[shot-read] ${s.app || "-"} ${s.proof ? "proof" : "no"} ${s.screen} ${Date.now() - t0} ms`);
    return NextResponse.json({ ok: true, app: s.app, proof: s.proof, screen: s.screen, rejected: s.rejected, analysis: asAnalysis(s) });
  } catch (e) { console.log(`[shot-read] ${e instanceof Error ? e.message.slice(0, 120) : e}`); return NextResponse.json({ ok: false }); }
  finally { on--; }
}
