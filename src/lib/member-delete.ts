import { patchAssigned } from "@/lib/admin-data";
import { noteMoved } from "@/lib/assign-patch";
import { sameName } from "@/lib/auth";
import { n8nConfig, readRows, upsertByClientId, type Row } from "@/lib/n8n";
import { ownerOf } from "@/lib/team";
import { logTransfers } from "@/lib/transfer-log";

/** v7.3: a user that still needs somebody. Finished ones stay with the old agent: his trades are counted there. */
export const openOf = (rows: Row[], name: string) => rows.filter(r => /^\d+$/.test(String(r.client_id || "")) && !["done", "not_interested"].includes(String(r.trade_status || "")) && sameName(ownerOf(r), name));

/** Every open user of `from` goes to `to` ("" = to nobody, everyone sees them). Written to the transfer history. */
export async function moveOpen(from: string, to: string, by: string) {
  const table = n8nConfig().tables.clients;
  const parts = await Promise.all(["bonus_status", "assigned_to"].map(c => readRows(table, { filter: { type: "and", filters: [{ columnName: c, condition: "isNotEmpty", value: null }] }, max: 20000 })));
  const list = openOf([...new Map(parts.flat().map(r => [String(r.client_id), r])).values()], from), ok: Row[] = [];
  for (let i = 0; i < list.length; i += 15) await Promise.all(list.slice(i, i + 15).map(r => upsertByClientId(table, String(r.client_id), { assigned_to: to }).then(() => ok.push(r), () => undefined)));
  patchAssigned(new Map(ok.map(r => [String(r.client_id), to])));
  noteMoved(ok.map(r => String(r.client_id)), to);
  await logTransfers(ok.map(r => ({ id: String(r.client_id), name: String(r.first_name || ""), from, to })), by).catch(e => console.log("[transfer-log] " + (e instanceof Error ? e.message : e)));
  return { moved: ok.length, failed: list.length - ok.length };
}
