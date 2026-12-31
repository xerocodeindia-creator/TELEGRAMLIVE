import { findByColumn, readRows, upsertByClientId } from "@/lib/n8n";
import { IS_AISHA } from "@/lib/brand";
import type { Range } from "@/lib/admin-data";
import { addMoney } from "@/lib/wallet";

// ASHISH TEAM v8.4 (31 Dec 2026): what the admin sent to an agent on his UPI ID or bank account, with the screenshot.
// "funds" = money for the users: it is added to his wallet at once. "advance" = his own money: taken off what is still to pay.
// Only the record of it; no real money moves here. One row per payment (client_id = its id), the screenshot in a table of its own.
const TABLE = "GdFACLbegMywQotD", SHOTS = "dMeL652tTxRNj1PH";
const IST = 5.5 * 3600 * 1000;
const dayOf = (t: number) => new Date(t + IST).toISOString().slice(0, 10);
const same = (a: string, b: string) => a.trim().toLowerCase() === b.trim().toLowerCase();
export type PayKind = "funds" | "advance";
export type Payout = { id: string; t: number; member: string; kind: PayKind; amount: number; note: string; shot: boolean; by: string };
const g = globalThis as unknown as { __payouts?: Payout[]; __payoutsLoad?: Promise<Payout[]>; __payoutsRun?: Promise<unknown> };

async function rows(): Promise<Payout[]> {
  if (IS_AISHA) return [];
  if (g.__payouts) return g.__payouts;
  return (g.__payoutsLoad ||= readRows(TABLE, { max: 20000, pageSize: 250 }).then(l => (g.__payouts = l.filter(x => x.client_id && String(x.gone || "") !== "1").map(x => ({ id: String(x.client_id), t: Date.parse(String(x.at)) || 0, member: String(x.member || ""), kind: x.kind === "advance" ? "advance" as const : "funds" as const, amount: Number(x.amount) || 0, note: String(x.note || ""), shot: String(x.shot || "") === "1", by: String(x.by_name || "") })).sort((a, b) => a.t - b.t))).finally(() => { g.__payoutsLoad = undefined; }));
}
/** One after the other: a second press of Save never writes the payment twice. */
function line<T>(f: () => Promise<T>): Promise<T> { const p = (g.__payoutsRun || Promise.resolve()).catch(() => undefined).then(f); g.__payoutsRun = p.catch(() => undefined); return p; }

export type PaySum = { funds: number; advance: number; n: number };
export const paySum = (l: Payout[]): PaySum => { const s = { funds: 0, advance: 0, n: l.length }; for (const x of l) s[x.kind] += x.amount; return s; };
/** Newest first. No name = everybody, no dates = all. */
export async function payouts(name = "", r?: { from: string; to: string }): Promise<Payout[]> {
  return (await rows()).filter(x => (!name || same(x.member, name)) && (!r || (dayOf(x.t) >= r.from && dayOf(x.t) <= r.to))).reverse();
}
export async function advanceIn(name: string, r: { from: string; to: string }) { return paySum(await payouts(name, r)).advance; }
export const thisMonth = (now = Date.now()): Range => ({ from: dayOf(now).slice(0, 8) + "01", to: dayOf(now) } as Range);

export function addPayout(p: Omit<Payout, "t" | "shot">, photo: string): Promise<{ pay: Payout; again: boolean }> {
  return line(async () => {
    const all = await rows(), old = all.find(x => x.id === p.id);
    if (old) return { pay: old, again: true };
    const pay: Payout = { ...p, t: Date.now(), shot: !!photo }, at = new Date(pay.t).toISOString();
    if (photo) await upsertByClientId(SHOTS, pay.id, { photo });
    await upsertByClientId(TABLE, pay.id, { member: pay.member, kind: pay.kind, amount: pay.amount, note: pay.note, shot: photo ? "1" : "", by_name: pay.by, at, gone: "" });
    if (pay.kind === "funds") {
      try { await addMoney(pay.member, pay.amount, "add", "Funds sent by the admin", pay.by); }
      catch (e) { await upsertByClientId(TABLE, pay.id, { gone: "1" }).catch(() => console.log(`[payout] ${pay.id} is saved without the wallet`)); throw e; }
    }
    all.push(pay);
    return { pay, again: false };
  });
}
/** Entered by mistake: it leaves the record, and funds leave the wallet again. */
export function dropPayout(id: string, by: string): Promise<Payout | null> {
  return line(async () => {
    const all = await rows(), i = all.findIndex(x => x.id === id), p = all[i];
    if (!p) return null;
    await upsertByClientId(TABLE, id, { gone: "1" });
    if (p.kind === "funds") {
      try { await addMoney(p.member, -p.amount, "fix", "A payment entry was deleted", by); }
      catch (e) { await upsertByClientId(TABLE, id, { gone: "" }).catch(() => console.log(`[payout] ${id} is deleted, the wallet is not changed`)); throw e; }
    }
    all.splice(all.indexOf(p), 1);
    return p;
  });
}
/** The screenshot; for an agent only his own. */
export async function payoutPhoto(id: string, name = ""): Promise<Buffer | null> {
  const p = (await rows()).find(x => x.id === id);
  if (!p || !p.shot || (name && !same(p.member, name))) return null;
  const r = await findByColumn(SHOTS, "client_id", id);
  return r?.photo ? Buffer.from(String(r.photo), "base64") : null;
}
