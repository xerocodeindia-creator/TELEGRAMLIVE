import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { listAccounts } from "@/lib/accounts";
import { raise } from "@/lib/alerts";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { allBanks, bankKey, bankOf, cleanBank, last4, saveBank, type Bank } from "@/lib/bank";
import { IS_AISHA } from "@/lib/brand";
import { listMembers } from "@/lib/team";

export const dynamic = "force-dynamic";
const json = (o: object, status = 200) => NextResponse.json(o, { status, headers: privateJsonHeaders });
/** An agent sees his own account with only the last 4 digits. */
const own = (b: Bank | null) => b && { ...b, account: last4(b.account) };

/** v8.3. Agent: his own bank account. Admin: all agents, or one with ?name=. */
export async function GET(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s) return jsonError("Unauthorized", 401);
  try {
    if (s.role === "member") return json({ bank: own(await bankOf(s.name)) });
    if (s.role !== "master") return jsonError("Not available", 403);
    const name = String(new URL(req.url).searchParams.get("name") || "");
    if (name) return json({ name, bank: await bankOf(name) });
    const [members, accounts, banks] = await Promise.all([listMembers(), listAccounts().catch(() => []), allBanks()]);
    const agents = members.filter(m => !accounts.length || accounts.some(a => a.active && bankKey(a.name) === bankKey(m.name))).map(m => ({ name: m.name, bank: banks.get(bankKey(m.name)) || null }));
    agents.sort((a, b) => Number(!!b.bank) - Number(!!a.bank) || a.name.localeCompare(b.name));
    return json({ agents });
  } catch { return json({ error: "Could not load, try again" }, 502); }
}
/** { holder, bank, account, ifsc, upi } from the agent himself. The admin is told, so nobody can change it quietly. */
export async function POST(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s) return jsonError("Unauthorized", 401);
  if (s.role !== "member" || !s.name) return jsonError("Agents only", 403);
  const b = cleanBank(await req.json().catch(() => ({})));
  if (typeof b === "string") return jsonError(b);
  try {
    const old = await bankOf(s.name);
    await saveBank(s.name, b);
    if (!old || old.account !== b.account || old.ifsc !== b.ifsc || old.upi !== b.upi)
      await raise(`bank:${bankKey(s.name)}:${Date.now()}`, old ? `${s.name} changed the bank account` : `${s.name} added a bank account`, `${b.bank}, ${last4(b.account)}.${old ? " Ask before you send money." : ""}`, false).catch(() => undefined);
    return json({ ok: true, bank: own({ ...b, at: Date.now() }) });
  } catch { return json({ error: "Not saved, try again" }, 502); }
}
