import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders, reqHost } from "@/lib/auth";
import { listAccounts } from "@/lib/accounts";
import { IS_AISHA } from "@/lib/brand";
import { listMembers } from "@/lib/team";
import { TRADE_TEMPLATES } from "@/lib/trade-templates";
import { rangeFor, type Range } from "@/lib/admin-data";
import { loadPayMonths, payButtons } from "@/lib/pay-month";
import { editFunds } from "@/lib/payouts";
import { addMoney, minusLimit, payRates, saveMinusLimit, savePayRates, setBalance, walletIn, walletOf } from "@/lib/wallet";

export const dynamic = "force-dynamic";
/** v8.1: ?range=custom&from=&to= → p = given, spent and payments of every agent in these dates. */
const asked = (req: Request): Range => { const q = new URL(req.url).searchParams; return rangeFor(q.get("range") || "today", q.get("from") || "", q.get("to") || ""); };
async function answer(r: Range) {
  const [members, accounts, rates] = await Promise.all([listMembers(), listAccounts().catch(() => []), payRates()]), limit = await minusLimit();
  const agents = [];
  for (const m of members) {
    const w = await walletOf(m.name), on = !accounts.length || accounts.some(a => a.active && a.name.toLowerCase() === m.name.toLowerCase());
    if (on || w.active) agents.push({ name: m.name, off: !on, ...w, p: (await walletIn(m.name, r)).p });
  }
  return { agents, limit, pm: payButtons(), from: r.from, to: r.to, apps: TRADE_TEMPLATES.map(t => ({ key: t.key, name: t.name, rs: rates[t.key] || 0 })) };
}
async function master() { const s = await getSession(); return s && s.role === "master" ? s : null; }
export async function GET(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  if (!(await master())) return jsonError("Admin only", 403);
  await loadPayMonths();
  try { return NextResponse.json(await answer(asked(req)), { headers: privateJsonHeaders }); }
  catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
/** { name, set: 0 } the balance becomes this · { name, amount, kind: "add" | "fix", note } · { name, edit: t, was: 200, amount: 350 } an amount he added is corrected (v9.0) · { limit: 500 } · { rates: { choice: 20, … } } (0 or empty = not fixed) */
export async function POST(req: Request) {
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await master();
  if (!s) return jsonError("Admin only", 403);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const b = await req.json().catch(() => ({})), by = s.name || "Admin";
  try {
    if (b.rates) await savePayRates(b.rates, by);
    else if (b.limit !== undefined) { if (!(await saveMinusLimit(b.limit, by))) return jsonError("Enter an amount from 20 to 100000"); }
    else {
      const m = (await listMembers()).find(x => x.name.toLowerCase() === String(b.name || "").trim().toLowerCase()), n = Math.round(Number(b.amount));
      if (!m) return jsonError("Agent not found");
      if (b.set !== undefined) {
        const to = Math.round(Number(b.set));
        if (b.set === "" || b.set === null || !Number.isFinite(to) || to < 0 || to > 100000) return jsonError("Enter a valid balance");
        await setBalance(m.name, to, by); console.log(`[wallet] ${m.name} = ${to} by ${by}`);
        return NextResponse.json(await answer(asked(req)), { headers: privateJsonHeaders });
      }
      if (b.edit !== undefined) {
        if (b.amount === "" || b.amount === null || !Number.isFinite(n) || n < 0 || n > 100000) return jsonError("Enter a valid amount");
        const e = await editFunds(m.name, Number(b.edit), Math.round(Number(b.was)), n); if (!e.ok) return jsonError(e.error, 409);
        console.log(`[wallet] ${m.name} entry of ${new Date(e.move.t).toISOString()}: ${e.was} -> ${n} by ${by}, balance ${e.wallet.balance}`);
        return NextResponse.json({ ok: true, balance: e.wallet.balance }, { headers: privateJsonHeaders });
      }
      if (!Number.isFinite(n) || !n || Math.abs(n) > 100000 || (b.kind !== "fix" && n < 0)) return jsonError("Enter a valid amount");
      await addMoney(m.name, n, b.kind === "fix" ? "fix" : "add", String(b.note || "").trim(), by);
      console.log(`[wallet] ${m.name} ${n > 0 ? "+" : ""}${n} by ${by}`);
    }
    return NextResponse.json(await answer(asked(req)), { headers: privateJsonHeaders });
  } catch (e) { return NextResponse.json({ error: "Not saved", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders }); }
}
