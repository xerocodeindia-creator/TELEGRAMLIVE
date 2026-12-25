import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders, sameName } from "@/lib/auth";
import { listAccounts } from "@/lib/accounts";
import { IS_AISHA } from "@/lib/brand";
import { listBreaks } from "@/lib/breaks";
import { findByColumn, n8nConfig } from "@/lib/n8n";
import { askHelp, canPay, closeHelp, helpFor, setBanks, upi } from "@/lib/pay-help";
import { isOnline, seenOf } from "@/lib/seen";
import { listMembers, memberBlock, ownerOf } from "@/lib/team";
import { TRADE_TEMPLATES } from "@/lib/trade-templates";
import { payRates } from "@/lib/wallet";

export const dynamic = "force-dynamic";
async function agent() { const s = IS_AISHA ? null : await getSession(); return s && s.role === "member" ? s : null; }
const bad = (e: unknown) => NextResponse.json({ error: "Not saved, try again", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders });

/** ?app=choice → teammates who are online now and can pay for it. */
export async function GET(req: Request) {
  const practice = await training(req); if (practice) return practice;
  const s = await agent();
  if (!s) return jsonError("Agents only", 403);
  try {
    const app = String(new URL(req.url).searchParams.get("app") || ""), now = Date.now();
    const [members, accounts, seen, rates, breaks] = await Promise.all([listMembers(), listAccounts().catch(() => []), seenOf(), payRates(), listBreaks(now)]), agents = [];
    for (const m of members) {
      const x = seen.get(m.name.toLowerCase());
      if (sameName(m.name, s.name) || !x || !isOnline(x, now) || (accounts.length && !accounts.some(a => a.active && sameName(a.name, m.name))) || breaks.some(b => b.status === "accepted" && b.until > now && sameName(b.name, m.name))) continue;
      const c = await canPay(m.name, rates[app] || 0);
      if (c.ok) agents.push({ name: m.name, sent: c.sent, limit: c.limit });
    }
    agents.sort((a, b) => a.sent - b.sent || a.name.localeCompare(b.name));
    return NextResponse.json({ agents, rs: rates[app] || 0 }, { headers: privateJsonHeaders });
  } catch (e) { return bad(e); }
}
/** { chatId, app, to } asks · { close: id } refuses / cancels · { banks: 2 } how many bank accounts he pays from */
export async function POST(req: Request) {
  const practice = await training(req); if (practice) return practice;
  const s = await agent();
  if (!s) return jsonError("Agents only", 403);
  const b = await req.json().catch(() => ({}));
  try {
    if (b.banks !== undefined) await setBanks(s.name, Number(b.banks));
    else if (b.close) { if (!(await closeHelp(String(b.close), s.name))) return jsonError("This request is not open any more", 409); }
    else {
      const chatId = String(b.chatId || ""), t = TRADE_TEMPLATES.find(x => x.key === String(b.app || "")), to = (await listMembers()).find(m => sameName(m.name, String(b.to || "")));
      if (!/^\d{1,24}$/.test(chatId) || !t || !to || sameName(to.name, s.name)) return jsonError("Choose the app and the teammate");
      const row = await findByColumn(n8nConfig().tables.clients, "client_id", chatId);
      if (!row) return jsonError("User not found", 404);
      const block = memberBlock(row, s.role, s.name, false);
      if (block) return jsonError(block, 403);
      const rs = (await payRates())[t.key] || 0, seen = (await seenOf()).get(to.name.toLowerCase());
      if (!seen || !isOnline(seen)) return jsonError(`${to.name} is offline now. Choose somebody else`, 409);
      if (!(await canPay(to.name, rs)).ok) return jsonError(`${to.name} cannot pay now. Choose somebody else`, 409);
      await askHelp({ chatId, user: String(row.first_name || "User").slice(0, 60), app: t.key, appName: t.name, rs, from: s.name, to: to.name });
      console.log(`[pay-help] ${chatId} ${t.key} ${s.name} > ${to.name} owner=${ownerOf(row)}`);
    }
    return NextResponse.json({ ok: true, help: await helpFor(s.name), upi: await upi(s.name) }, { headers: privateJsonHeaders });
  } catch (e) { return bad(e); }
}
