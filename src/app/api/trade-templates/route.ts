import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { payRates, walletOf } from "@/lib/wallet";
import { getTemplates } from "@/lib/trade-templates";

export const dynamic = "force-dynamic";

// Team app (Aisha and Aarohi): trade campaigns and their "after payment" message.
export async function GET(req: Request) {
  const practice = await training(req); if (practice) return practice;
  const s = await getSession();
  if (!s) return jsonError("Unauthorized", 401);
  if (!IS_AISHA && s.role === "member") {
    // v6.2: what this payment takes from his wallet (rs 0 = not fixed, the app asks him).
    const [w, rates, list] = await Promise.all([walletOf(s.name).catch(() => null), payRates().catch(() => ({} as Record<string, number>)), getTemplates()]);
    if (w?.active) return NextResponse.json({ templates: list.map(t => ({ ...t, rs: rates[t.key] || 0 })), wallet: { active: true, balance: w.balance } }, { headers: privateJsonHeaders });
  }
  return NextResponse.json({ templates: await getTemplates() }, { headers: privateJsonHeaders });
}
