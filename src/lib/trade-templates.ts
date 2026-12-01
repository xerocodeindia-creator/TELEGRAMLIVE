// Aisha team app: the message sent together with the payment screenshot, per trade campaign.
// Add a campaign here (key, name shown in the app, message) — the app picks it up without a new APK.
import { IS_AISHA } from "@/lib/brand";

export type TradeTemplate = { key: string; name: string; message: string };

const BASE: TradeTemplate[] = [
  {
    key: "choice",
    name: "Choice",
    message: "Search Share name\n(Idea)\nAND 1st wala select kriye...\nThen quantity 1\nSelect - Market price \nDelivery mein tick krke buy kriye then screenshot bhjeye!! ☺️",
  },
];

// Ashish Team (2 Dec 2026): "Payment" asks which app the funds are for — Choice / Angel / HDFC (no Others).
// Same trade steps text for all three until Ashish gives app-wise text. Team Dhruv keeps only Choice.
const BUY_STEPS = BASE[0].message;
export const TRADE_TEMPLATES: TradeTemplate[] = IS_AISHA ? BASE : [
  { key: "choice", name: "Choice", message: BUY_STEPS },
  { key: "angel", name: "Angel", message: BUY_STEPS },
  { key: "hdfc", name: "HDFC", message: BUY_STEPS },
];
