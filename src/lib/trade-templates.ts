// Aisha team app: the message sent together with the payment screenshot, per trade campaign.
// Add a campaign here (key, name shown in the app, message) — the app picks it up without a new APK.
import { IS_AISHA } from "@/lib/brand";
import { readRows } from "@/lib/n8n";

export type TradeTemplate = { key: string; name: string; message: string };

const BASE: TradeTemplate[] = [
  {
    key: "choice",
    name: "Choice",
    message: "Search Share name\n(Idea)\nAND 1st wala select kriye...\nThen quantity 1\nSelect - Market price \nDelivery mein tick krke buy kriye then screenshot bhjeye!! ☺️",
  },
];

// Ashish Team (2 Dec 2026): "Payment" asks which app the funds are for — Choice / Angel / HDFC / Others
// (+ a custom message in the app). The admin can change each app's default message from the app (Admin → ⚙️):
// saved in n8n table aarohi_trade_messages (client_id = app key, message). Team Dhruv v2.4 (6 Dec 2026): same 4 apps,
// saved in aisha_trade_messages.
const BUY_STEPS = BASE[0].message;
export const TRADE_TEMPLATES: TradeTemplate[] = [
  { key: "choice", name: "Choice", message: BUY_STEPS },
  { key: "angel", name: "Angel", message: BUY_STEPS },
  ...(IS_AISHA ? [] : [{ key: "5paisa", name: "5paisa", message: BUY_STEPS }, { key: "stocko", name: "Stocko", message: BUY_STEPS }]),
  { key: "hdfc", name: "HDFC", message: BUY_STEPS },
  { key: "others", name: "Others", message: BUY_STEPS },
];
export const TRADE_MESSAGES_TABLE = IS_AISHA ? "vdl7EhHgquNtB18z" : "HEkaGwXG4Xvm7Z19";
let saved: { at: number; map: Map<string, string> } | null = null;

export function forgetSavedMessages() { saved = null; }

/** Templates with the admin's saved messages (cached 60 s; on any error the defaults are used). */
export async function getTemplates(): Promise<TradeTemplate[]> {
  if (!saved || Date.now() - saved.at > 60_000) {
    try {
      const rows = await readRows(TRADE_MESSAGES_TABLE, { max: 50 });
      const map = new Map<string, string>();
      for (const r of rows) if (String(r.message || "").trim()) map.set(String(r.client_id || ""), String(r.message));
      saved = { at: Date.now(), map };
    } catch { return TRADE_TEMPLATES; }
  }
  return TRADE_TEMPLATES.map(t => ({ ...t, message: saved!.map.get(t.key) || t.message }));
}
