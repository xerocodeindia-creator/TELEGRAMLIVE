import { sameName, type Session } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { hasMoves, movedTo } from "@/lib/assign-patch";
import { dutyFor } from "@/lib/duty";
import { helpFor, upi } from "@/lib/pay-help";
import { praiseOf } from "@/lib/praise";
import { listMembers } from "@/lib/team";
import { payRates, walletOf } from "@/lib/wallet";

const SWR = !IS_AISHA;
// Ashish Team roles (27 Nov 2026, Aarohi only): a team member sees only users given to him (plus not-yet-given ones);
// users he marked Done are locked (no messages shown). Master / website see everything.
export async function viewFor(body: any, session: Session | null, bonusOnly = false, asMember = "") {
  const role = session?.role || "web";
  const readAt = Number(body.readAt) || 0;
  if (SWR && readAt && hasMoves(readAt)) body = { ...body, users: (body.users as any[]).map(u => { const to = movedTo(u.id, readAt); return to === undefined ? u : { ...u, assignedTo: to }; }) };
  // Ashish Team (2 Dec 2026): the master admin opens one member's chats — only users given to that member.
  if (role === "master" && asMember) {
    if (bonusOnly) body = { ...body, users: (body.users as any[]).filter(u => u.bonus) };
    return { ...body, users: (body.users as any[]).filter(u => sameName(u.assignedTo, asMember)), role, me: { name: asMember }, viewing: asMember };
  }
  // Ashish Team v2.0 + Team Dhruv v2.0 (1 Dec 2026) ask only for bonus users (?bonusOnly=1): smaller answer, faster list.
  if (bonusOnly) body = { ...body, users: (body.users as any[]).filter(u => u.bonus) };
  if (role !== "member") return { ...body, role, me: session ? { name: session.name } : null };
  const me = session!.name;
  const members = await listMembers().catch(() => []);
  const target = members.find(m => sameName(m.name, me))?.target || 0;
  const users = (body.users as any[])
    .filter(u => !u.assignedTo || sameName(u.assignedTo, me))
    .map(u => u.tradeStatus === "done" ? { ...u, last: null, unread: 0, locked: true } : u);
  // v6.2: his wallet and today's duty, shown next to his name.
  let more = {};
  if (!IS_AISHA) try { const [w, d, u, h, r, p, no] = await Promise.all([walletOf(me), dutyFor(me), upi(me), helpFor(me), payRates(), praiseOf(me).catch(() => undefined), praiseOf(me, "notify").catch(() => undefined)]); more = { ...(w.active ? { wallet: w.balance, low: Math.max(20, ...Object.values(r)) } : {}), duty: d, upi: u, help: h, ...(p ? { praise: p } : {}), ...(no ? { notify: no } : {}) }; } catch {}
  return { ...body, users, role, me: { name: me, target, ...more } };
}
