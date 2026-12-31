import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { listAccounts, listCallers } from "@/lib/accounts";
import { rangeFor } from "@/lib/admin-data";
import { getSession, jsonError, privateJsonHeaders, reqHost } from "@/lib/auth";
import { allBanks, bankKey } from "@/lib/bank";
import { IS_AISHA } from "@/lib/brand";
import { loadPayMonths, monthName, okMonth, payButtons } from "@/lib/pay-month";
import { addPayout, dropPayout, payouts, paySum, payViews, thisMonth, type PayKind } from "@/lib/payouts";
import { praise } from "@/lib/praise";
import { listPeople } from "@/lib/team";
import { addNote } from "@/lib/tq-live";

export const dynamic = "force-dynamic";
const json = (o: object, status = 200) => NextResponse.json(o, { status, headers: privateJsonHeaders });

/** v8.4. Agent: what he received (this month's sums, the newest 100). Admin: everybody in these dates (?range=custom&from=&to=), or one
 *  agent with ?name= and his UPI ID and bank account. */
export async function GET(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession(true);
  if (!s) return jsonError("Unauthorized", 401);
  try {
    await loadPayMonths();
    const own = new URL(req.url).searchParams;
    if (s.role === "member" && s.name && own.get("range")) { const r = rangeFor(own.get("range")!, own.get("from") || "", own.get("to") || ""), l = await payouts(s.name, r); return json({ pm: payButtons(), from: r.from, to: r.to, sum: paySum(l), list: l.slice(0, 300) }); } // v8.6
    if (s.role === "member" && s.name) return json({ month: paySum(await payouts(s.name, thisMonth())), list: (await payouts(s.name)).slice(0, 100) });
    if (s.role !== "master") return jsonError("Not available", 403);
    const q = new URL(req.url).searchParams, name = String(q.get("name") || "");
    if (name) return json({ name, bank: (await allBanks()).get(bankKey(name)) || null, month: paySum(await payouts(name, thisMonth())), pays: await payViews(name), list: (await payouts(name)).slice(0, 200) });
    const r = rangeFor(q.get("range") || "month", q.get("from") || "", q.get("to") || "");
    const [list, every, members, accounts, banks] = await Promise.all([payouts("", r), payouts(), listPeople(), listAccounts().catch(() => []), allBanks()]);
    const names = members.map(m => m.name).filter(n => !accounts.length || accounts.some(a => a.active && bankKey(a.name) === bankKey(n)));
    for (const x of list) if (!names.some(n => bankKey(n) === bankKey(x.member))) names.push(x.member);
    const agents = names.map(n => { const b = banks.get(bankKey(n)), k = bankKey(n); return { name: n, ...paySum(list.filter(x => bankKey(x.member) === k)), last: every.find(x => bankKey(x.member) === k)?.t || 0, upi: b?.upi || "", bank: !!b?.account }; });
    agents.sort((a, b) => b.funds + b.advance + b.salary - a.funds - a.advance - a.salary || a.name.localeCompare(b.name));
    return json({ from: r.from, to: r.to, pm: payButtons(), sum: paySum(list), agents, list: list.slice(0, 500) });
  } catch { return json({ error: "Could not load, try again" }, 502); }
}

/** Admin only. { id, name, kind: "funds" | "advance" | "salary", amount, note, month (salary: "2026-12"), imageBase64 } or { remove: id }. The id is made once per form. */
export async function POST(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession(true);
  if (!s) return jsonError("Unauthorized", 401);
  if (s.role !== "master") return jsonError("Not available", 403);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  const b = await req.json().catch(() => ({})), by = s.name || "Admin";
  try {
    if (b.remove) {
      const p = await dropPayout(String(b.remove), by);
      if (!p) return jsonError("Payment not found", 404);
      console.log(`[payout] ${p.id} deleted by ${by}`);
      return json({ ok: true });
    }
    const id = String(b.id || ""), kind = String(b.kind || ""), amount = Number(b.amount), note = String(b.note || "").replace(/\s+/g, " ").trim().slice(0, 200), img = String(b.imageBase64 || "");
    if (!/^[a-z0-9-]{16,60}$/i.test(id)) return jsonError("Please open the form again");
    const month = kind === "salary" ? String(b.month || "") : "";
    if (kind !== "funds" && kind !== "advance" && kind !== "salary") return jsonError("Choose Funds, Advance or Salary");
    if (kind === "salary" && !okMonth(month)) return jsonError("Choose the month of the salary");
    if (!Number.isInteger(amount) || amount < 1 || amount > 200000) return jsonError("Enter an amount from 1 to 200000");
    if (img.length > 1_500_000) return jsonError("The screenshot is too big");
    if (img && (!/^[A-Za-z0-9+/=]+$/.test(img) || !img.startsWith("/9j/"))) return jsonError("Choose a photo");
    const m = (await listPeople()).find(x => bankKey(x.name) === bankKey(String(b.name || "")));
    if (!m) return jsonError("Agent not found");
    if (kind === "funds" && (await listCallers()).some(n => bankKey(n) === bankKey(m.name))) return jsonError("A telecaller has no wallet. Choose Advance or Salary");
    const { pay, again } = await addPayout({ id, member: m.name, kind: kind as PayKind, amount, note, by, month }, img);
    if (!again) {
      console.log(`[payout] ${pay.id} ${m.name} ${kind} ${amount} by ${by}`);
      const text = `₹${amount.toLocaleString("en-IN")} sent to you as ${kind === "funds" ? "funds for trades. It is added to your wallet" : kind === "salary" ? "salary for " + monthName(month) : "an advance"}.${note ? " " + note : ""}`;
      await praise(m.name, by, text, "notify").then(() => addNote(m.name, by, text)).catch(() => undefined);
    }
    return json({ ok: true, pay });
  } catch { return json({ error: "Not saved, try again" }, 502); }
}
