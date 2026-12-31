import { findByColumn, readRows, upsertByClientId, type Row } from "@/lib/n8n";

// ASHISH TEAM v8.3 (31 Dec 2026): the bank account an agent gets his own earnings on. He types it on his profile; only he and the admin
// can see it. Never write these numbers to a log.
const TABLE = "AXFHnzPg85IlOb2H";
export type Bank = { holder: string; bank: string; account: string; ifsc: string; upi: string; at: number; upiAt?: number };
export const bankKey = (name: string) => name.replace(/ \(deleted\)$/, "").replace(/\s+/g, " ").trim().toLowerCase();
const of = (r: Row): Bank => ({ holder: String(r.holder || ""), bank: String(r.bank || ""), account: String(r.account || ""), ifsc: String(r.ifsc || ""), upi: String(r.upi || ""), at: Date.parse(String(r.updated_iso || "")) || 0, upiAt: Date.parse(String(r.upi_iso || "")) || 0 });
export const last4 = (s: string) => s ? "•••• " + s.slice(-4) : "";
const UPI = /^[A-Za-z0-9._-]{2,60}@[A-Za-z][A-Za-z0-9.]{1,30}$/, UPI_BAD = "The UPI ID is not right. Example: name@okaxis";
/** v8.4: the UPI ID has its own card, also without a bank account. */
export function cleanUpi(v: unknown): { upi: string } | string { const upi = String(v ?? "").replace(/\s/g, ""); return UPI.test(upi) ? { upi } : UPI_BAD; }
export async function saveUpi(name: string, upi: string) { await upsertByClientId(TABLE, bankKey(name), { name, upi, upi_iso: new Date().toISOString() }); }

/** Checked before saving: a wrong number would send the money to somebody else. */
export function cleanBank(v: Record<string, unknown>): Omit<Bank, "at"> | string {
  const t = (x: unknown, n: number) => String(x ?? "").replace(/\s+/g, " ").trim().slice(0, n);
  const holder = t(v.holder, 80), bank = t(v.bank, 60), account = t(v.account, 40).replace(/[\s-]/g, ""), ifsc = t(v.ifsc, 20).replace(/\s/g, "").toUpperCase(), upi = t(v.upi, 80).replace(/\s/g, "");
  if (holder.length < 3 || /\d/.test(holder)) return "Write the name as it is in the bank";
  if (bank.length < 2) return "Write the bank name";
  if (!/^\d{9,18}$/.test(account) || /^0+$/.test(account)) return "The account number must have 9 to 18 digits";
  if (!/^[A-Z]{4}0[A-Z0-9]{6}$/.test(ifsc)) return "The IFSC code is not right. Example: SBIN0001234";
  if (upi && !UPI.test(upi)) return UPI_BAD;
  return { holder, bank, account, ifsc, upi };
}
export async function bankOf(name: string): Promise<Bank | null> { const r = await findByColumn(TABLE, "client_id", bankKey(name)); return r && (r.account || r.upi) ? of(r) : null; }
export async function allBanks(): Promise<Map<string, Bank>> { return new Map((await readRows(TABLE, { max: 500 })).filter(r => r.account || r.upi).map(r => [String(r.client_id), of(r)])); }
export async function saveBank(name: string, b: Omit<Bank, "at">) { await upsertByClientId(TABLE, bankKey(name), { name, ...b, updated_iso: new Date().toISOString() }); }
