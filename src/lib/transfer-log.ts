import { insertRows, readRows, type Row } from "@/lib/n8n";
import { IS_AISHA } from "@/lib/brand";

// Ashish Team v6.0 (25 Dec 2026): whose chats went to whom and when. One row per transfer (from → to), Aarohi only.
const TABLE = process.env.N8N_TRANSFER_LOG_TABLE_ID || (IS_AISHA ? "" : "4FH20NNRC8sWixVu");
type Move = { id: string; name: string; from: string; to: string };

export async function logTransfers(moves: Move[], by: string) {
  if (!TABLE || !moves.length) return;
  const groups = new Map<string, Move[]>();
  for (const m of moves) { const k = m.from + "\u0000" + m.to; (groups.get(k) || groups.set(k, []).get(k)!).push(m); }
  const at = new Date().toISOString();
  await insertRows(TABLE, [...groups.values()].map(g => ({ at, from_member: g[0].from, to_member: g[0].to, chats: g.length, names: g.slice(0, 40).map(x => x.name.replace(/\s+/g, " ").trim() || x.id).join(", ").slice(0, 900), by_admin: by.slice(0, 40) })));
}

export async function listTransfers() {
  if (!TABLE) return [];
  const rows = await readRows(TABLE, { max: 200, pageSize: 200, sortBy: "id:desc" });
  return rows.map((r: Row) => ({ at: String(r.at || r.createdAt || ""), from: String(r.from_member || ""), to: String(r.to_member || ""), chats: Number(r.chats) || 0, names: String(r.names || ""), by: String(r.by_admin || "") }));
}
