// v8.9 (1 Jan 2027, Aarohi): reads the text of one trade screenshot (Angel One or Choice FinX). Only rules, no AI.
// filled / total = the "0/2 Shares" of an order. A trade is done when at least one share went through.
export type Order = { filled: number; total: number; side: "buy" | "sell" | "" };
export type Screen = { app: "angel" | "choice" | ""; orders: Order[]; done: boolean; convert: boolean; scheduled: boolean; rejected: string; form: boolean; money: boolean; sure: boolean };

const ANGEL: RegExp[] = [/convert to market/i, /today.?s order history/i, /broker order no/i, /exit at market/i, /secure exit/i, /expiry (tue|thu)/i, /order summary/i, /executed quantity/i, /angel one/i, /\b(del|int|margin)\s+(nse|bse)\b/i, /home\s+watchlist\s+portfolio/i, /place (buy|sell) order/i, /\d\s*\/\s*\d+\s*shares?\b/i, /no\.? of shares/i, /\d\s*shares?\s*.{0,3}avg/i, /pay later/i];
const CHOICE: RegExp[] = [/\bmf orders\b/i, /overall p\s?&\s?l/i, /traded value/i, /amo submitted/i, /cancel.all orders/i, /qty\s*\d+\s*\/\s*\d+\s*@/i, /(buy|sell)\s*.{1,3}\s*delivery/i, /swipe to (buy|sell)/i, /confirm (buy|sell) order/i, /3x margin benefit/i, /choice ?finx|finx\.choice/i, /stocks?\s+watchlist\s+orders\s+portfolio/i, /expert picks/i, /delivery \(3x\)/i];
const hits = (l: RegExp[], t: string) => l.reduce((n, r) => n + (r.test(t) ? 1 : 0), 0);
const num = (s: string) => Number(s.replace(/[oOQ]/g, "0").replace(/[lI|]/g, "1"));
const D = "([0-9oOlI]{1,5})";

export function readScreen(raw: string): Screen {
  const t = raw.replace(/[ \t]+/g, " ").replace(/\n\s*\n+/g, "\n").trim(), one = t.replace(/\s+/g, " ");
  const a = hits(ANGEL, one), c = hits(CHOICE, one), app: Screen["app"] = a > c ? "angel" : c > a ? "choice" : "";
  const orders: Order[] = [], put = (f: string, n: string, side = "") => { const x = num(f), y = num(n); if (Number.isFinite(x) && Number.isFinite(y) && y > 0 && x <= y) orders.push({ filled: x, total: y, side: /sell/i.test(side) ? "sell" : /buy/i.test(side) ? "buy" : "" }); };
  if (app === "angel") {
    for (const m of one.matchAll(new RegExp(`(?<![\\d.])${D}\\s?/\\s?${D}\\s?Shares?\\b(.{0,60})`, "gi"))) put(m[1], m[2], (m[3].match(/\b(buy|sell)\b/i) || [""])[0]);
    // Order details: "Executed Quantity ... 2 /2"
    if (!orders.length && /executed quantity/i.test(one)) { const m = one.match(new RegExp(`executed quantity.{0,60}?(?<![\\d.])${D}\\s?/\\s?${D}(?![\\d/])`, "i")); if (m) put(m[1], m[2], (one.match(/action\s*(buy|sell)/i) || [""])[0]); }
    if (!orders.some(o => o.filled > 0) && /order has been successfully executed/i.test(one)) orders.push({ filled: 1, total: 1, side: "" });
    // Positions: "2 Shares • Avg. 0.97"
    for (const m of one.matchAll(new RegExp(`(?<![\\d./])${D}\\s?Shares?\\s?\\S{0,2}\\s?Avg`, "gi"))) if (num(m[1]) > 0) put(m[1], m[1], "buy");
    // Holdings: "Qty. 1  Avg. Buy Price 0.95"
    for (const m of one.matchAll(new RegExp(`Qty\\.?\\s?:?\\s?${D}(?![\\d/]).{0,16}?Avg\\.? ?(?:Buy )?Price`, "gi"))) if (num(m[1]) > 0) put(m[1], m[1], "buy");
  } else if (app === "choice") {
    for (const m of one.matchAll(new RegExp(`Qty\\s?:?\\s?${D}\\s?/\\s?${D}`, "gi"))) put(m[1], m[2]);
    // Positions: a row with an average price is a finished trade, "Qty 1"
    if (!orders.length && /avg\.? ?price/i.test(one) && /traded value|overall p|ltp/i.test(one) && !/\bamo\b/i.test(one)) { const m = one.match(new RegExp(`(?:Qty|Quantity)\\s?:?\\s?${D}(?![\\d/])`, "i")); const n = m ? Math.max(1, num(m[1])) : 1; orders.push({ filled: n, total: n, side: /\bsell\b/i.test(one) && !/\bbuy\b/i.test(one) ? "sell" : "buy" }); }
  }
  const demo = /\bsample\b.{0,12}\bdemo\b|\bdemo\b.{0,12}\bsample\b|paper trad|virtual trad/i.test(one); // a practice screen is not a trade
  const rejected = /insufficient (funds|margin|balance)|add at ?least|order rejected/i.test(one) ? (/insufficient/i.test(one) ? "money" : "rejected") : /not allowed|rejected by|rms:/i.test(one) ? "rejected" : "";
  return {
    app, orders, done: !demo && orders.some(o => o.filled > 0), convert: /convert to market/i.test(one),
    scheduled: /order scheduled|\bscheduled\b|scheduled for|\bamo\b|market open\b|next trading window|account activation in progress|as soon as your account is/i.test(one), rejected,
    form: /place (buy|sell) order|swipe to (buy|sell)|confirm (buy|sell) order|no\.? of shares|add funds\b.*\bbuy\b/i.test(one), money: /available for trading|ledger balance|payment of|upi id|paid to|transaction id/i.test(one),
    sure: Math.max(a, c) >= 2 || app === "" && one.length > 60 && a + c === 0,
  };
}
