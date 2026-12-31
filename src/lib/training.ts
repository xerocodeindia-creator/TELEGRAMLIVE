import { NextResponse } from "next/server";
import { jsonError, privateJsonHeaders, trainee } from "@/lib/auth";
import { cleanRules, getRules } from "@/lib/breaks";
import { totals, type Earn, earnSum } from "@/lib/earn";
import { TRADE_SAMPLE } from "@/lib/training-photo";
import { getTemplates } from "@/lib/trade-templates";
import { normApp, overall, type TradeMap } from "@/lib/trade-apps";
import { PAY_RATES, payRates } from "@/lib/wallet";

// Practice login for new agents (26 Dec 2026). Everything here lives only in the memory of the server: invented users who answer by a
// script. Nothing is read from or written to the real tables, nothing goes to Telegram, and a practice login is refused by every other
// route (requireAdmin / getSession do not know it). Every login has its own practice, from the beginning.
const MATE = "Demo Teammate", MIN = 60000, IST = 5.5 * 3600000;
type Msg = { id: number; chatId: string; name: string; direction: "in" | "admin" | "bot"; type: string; text: string; fileId: string; time: string; status: string; tgId: number };
type U = { id: string; name: string; phone: string; apps: string[]; owner: string; status: string; campaign: string; by: string; at: number; trades: TradeMap; msgs: Msg[]; says: string[]; paidSays: string[]; pic: boolean; payer: Record<string, string> };
type Help = { id: string; chatId: string; user: string; app: string; appName: string; rs: number; from: string; to: string; t: number; at: number; status: string };
type Pay = { t: number; member: string; kind: string; amount: number; app: string; chatId: string; user: string; note: string; by: string };
type State = { name: string; born: number; used: number; seq: number; users: U[]; later: { at: number; run: (t: number) => void }[]; wallet: Pay[]; earn: Earn[]; banks: number; help: Help[]; files: Map<string, { type: string; data: Buffer }> };
const g = globalThis as unknown as { __training?: Map<string, State> };
const all = (): Map<string, State> => (g.__training ||= new Map());

function say(s: State, u: U, direction: Msg["direction"], text: string, t: number, fileId = "") {
  u.msgs.push({ id: ++s.seq, chatId: u.id, name: direction === "in" ? u.name : "Admin", direction, type: fileId ? "photo" : "text", text, fileId, time: new Date(t).toISOString(), status: direction === "in" ? "received" : direction === "bot" ? "sent" : "manual_admin", tgId: s.seq });
}
/** name, app, tab, what was said so far (> = the bot or an agent), the answers to the trainee, the answers after the payment */
const PEOPLE: { name: string; app: string; status?: string; talk: string[]; says: string[]; paid?: string[]; pic?: boolean; more?: TradeMap; owner?: string }[] = [
  { name: "Ravi", app: "choice", talk: [">Apka Bonus Ready Hai ‼️", "Ha mujhe bonus chahiye", "Kya karna hoga?"], says: ["Haan, Choice ka account open hai", "Mera UPI: demo.ravi@training", "Ok"], pic: true },
  { name: "Neha", app: "angel", talk: [">Apka Bonus Ready Hai ‼️", "Hello mam", "UPI ID: demo.neha@training"], says: ["Ok, payment ka wait kar rahi hu"], pic: true },
  { name: "Amit", app: "choice", talk: [">Apka Bonus Ready Hai ‼️", "Ye fraud to nahi hai na?"], says: ["Mera paisa to nahi katega?", "Theek hai samajh gaya", "UPI: demo.amit@training"], pic: true },
  { name: "Deepak", app: "choice", talk: [">Apka Bonus Ready Hai ‼️", "₹20 me kya hoga, ₹200 bhejo"], says: ["Pehle wale agent ne to bola tha zyada milega", "Accha theek hai, demo.deepak@training"], paid: ["Aa gaye. Kaunsa share lena hai?"], pic: true },
  { name: "Anjali", app: "angel", talk: [">Apka Bonus Ready Hai ‼️", "Mere pass UPI nahi hai"], says: ["Papa ka chalega?", "Ok, demo.papa@training"], pic: true },
  { name: "Pooja", app: "choice", talk: [">Apka Bonus Ready Hai ‼️", "Mujhe trade nahi karna"], says: ["Nahi, rehne do", "Please message mat karo"] },
  { name: "Imran", app: "choice", more: { choice: "pending", angel: "pending" }, talk: [">Apka Bonus Ready Hai ‼️", "Maine Choice aur Angel dono khola hai", "demo.imran@training"], says: ["Dono me trade karna hai kya?", "Ok"], pic: true },
  { name: "Sunita", app: "choice", talk: [">Apka Bonus Ready Hai ‼️"], says: ["Hello, kaun?", "Accha ha, account khola tha", "demo.sunita@training"], pic: true },
  { name: "Suresh", app: "choice", status: "payment_sent", talk: ["demo.suresh@training", ">Search Share name, quantity 1, Market price, Delivery me tick karke buy kariye", "Paise aa gaye par share nahi mil raha"], says: ["Ok mil gaya, kharid raha hu", "pic:Ho gaya"] },
  { name: "Kavita", app: "angel", status: "payment_sent", talk: ["demo.kavita@training", ">Search Share name, quantity 1, Market price, Delivery me tick karke buy kariye", "pic:Le liya mam"], says: ["Mera bonus kab aayega?", "Thank you"] },
  { name: "Manoj", app: "choice", status: "done", talk: ["pic:Done", ">Thank you!"], says: [] },
  { name: "Rekha", app: "angel", status: "not_interested", talk: [">Apka Bonus Ready Hai ‼️", "Nahi chahiye"], says: ["Bola na nahi chahiye"] },
  { name: "Vikas", app: "choice", owner: MATE, talk: [">Apka Bonus Ready Hai ‼️", "Mera UPI demo.vikas@training", ">Payment aa raha hai"], says: [] },
];
// More of the same kinds (26 Dec 2026, Ashish: far too few users), so a trainee can work for an hour and move them around.
const ASK = ">Apka Bonus Ready Hai ‼️", BUY = ">Search Share name, quantity 1, Market price, Delivery me tick karke buy kariye";
type P = (typeof PEOPLE)[number];
const KINDS: ((n: string, app: string) => P)[] = [
  (n, app) => ({ name: n, app, talk: [ASK, "Haan bataiye"], says: ["Account to khul gaya hai", `Mera UPI: demo.${n.toLowerCase()}@training`, "Ok"], pic: true }),
  (n, app) => ({ name: n, app, talk: [ASK, "Bonus kaise milega?", `demo.${n.toLowerCase()}@training`], says: ["Ok, wait kar raha hu"], pic: true }),
  (n, app) => ({ name: n, app, talk: [ASK, "Isme loss hua to?"], says: ["Achha, paisa aap doge?", `Theek hai, demo.${n.toLowerCase()}@training`], pic: true }),
  (n, app) => ({ name: n, app, talk: [ASK, "Hello", "Koi hai?"], says: ["Kab se wait kar raha hu", `UPI: demo.${n.toLowerCase()}@training`], paid: ["Aa gaye", "Share ka naam batao"], pic: true }),
  (n, app) => ({ name: n, app, talk: [ASK, "Abhi office me hu, baad me karta hu"], says: ["Sham ko karunga", `Chalo abhi kar deta hu, demo.${n.toLowerCase()}@training`], pic: true }),
  (n, app) => ({ name: n, app, talk: [ASK, "App ka login nahi ho raha"], says: ["OTP nahi aa raha", "Ho gaya login", `demo.${n.toLowerCase()}@training`], pic: true }),
  (n, app) => ({ name: n, app, talk: [ASK, "Nahi karna mujhe"], says: ["Interest nahi hai", "Bas karo message karna"] }),
  (n, app) => ({ name: n, app, status: "payment_sent", talk: [`demo.${n.toLowerCase()}@training`, BUY, "Market band dikha raha hai"], says: ["Ab khul gaya", "pic:Kharid liya"] }),
  (n, app) => ({ name: n, app, status: "payment_sent", talk: [`demo.${n.toLowerCase()}@training`, BUY, "pic:Ho gaya"], says: ["Thank you", "Aur kuch karna hai?"] }),
  (n, app) => ({ name: n, app, status: "payment_sent", talk: [`demo.${n.toLowerCase()}@training`, BUY], says: ["Haan dekh raha hu", "pic:Buy kar liya"] }),
];
const NAMES = "Arjun Kiran Sameer Divya Rohit Meena Faizan Komal Vijay Asha Tarun Nisha Gopal Seema Yash Farhan Payal Naveen Ritu Mohit Anita Sahil Jyoti Harish Lata Nitin Rani Akash Usha Dinesh Kajal Pankaj Geeta Irfan Swati Lokesh Babita Umesh Shreya Rakesh".split(" ");
const SILENT = "Bhavesh Chitra Hemant Ishita Jatin Madhu Omkar Preeti Santosh Tina".split(" ");
const EVERYONE: P[] = [...PEOPLE.slice(0, -1), ...NAMES.map((n, i) => KINDS[i % KINDS.length](n, i % 3 === 1 ? "angel" : "choice")), ...SILENT.map((n, i): P => ({ name: n, app: i % 2 ? "angel" : "choice", talk: [ASK], says: ["Haan boliye", `demo.${n.toLowerCase()}@training`], pic: true })), PEOPLE[PEOPLE.length - 1]];

function speak(s: State, u: U, line: string, t: number) { const pic = line.startsWith("pic:"), out = line.startsWith(">"); say(s, u, out ? "bot" : "in", line.replace(/^(pic:|>)/, ""), t, pic ? "training-trade" : ""); }

export function fresh(name: string, now = Date.now()): State {
  const s: State = { name, born: now, used: now, seq: 0, users: [], later: [], wallet: [{ t: now - 60 * MIN, member: name, kind: "add", amount: 5000, app: "", chatId: "", user: "", note: "", by: "Admin" }], earn: [], banks: 2, help: [], files: new Map() };
  EVERYONE.forEach((p, i) => {
    const u: U = { id: String(900000001 + i), name: `${p.name} (Demo)`, phone: "", apps: [p.app === "angel" ? "Angel One" : "Choice FinX"], owner: p.owner || name, status: p.status || "", campaign: p.status ? p.app : "", by: p.status ? name : "", at: p.status ? now - (30 + i) * MIN : 0,
      trades: p.more || { [p.app]: p.status === "done" ? "done" : p.status === "payment_sent" ? "payment_sent" : "pending" }, msgs: [], says: [...p.says], paidSays: p.paid || ["Paise aa gaye 🙏 ab kya karna hai?"], pic: !!p.pic, payer: p.status ? { [p.app]: name } : {} };
    if (p.more) u.apps = ["Angel One", "Choice FinX"];
    p.talk.forEach((x, k) => speak(s, u, x, now - (3 + i * 4) * MIN - (p.talk.length - k) * MIN));
    s.users.push(u);
  });
  // Those who have not answered yet write by themselves, one every two minutes, as on a real day.
  SILENT.forEach((n, i) => { const u = s.users.find(x => x.name === `${n} (Demo)`)!; s.later.push({ at: now + (i + 1) * 2 * MIN, run: t => { if (!u.msgs.some(m => m.direction === "in")) speak(s, u, i % 2 ? "Ye bonus kya hai?" : "Hello, message aaya tha", t); } }); });
  const v = s.users[s.users.length - 1];
  s.help.push({ id: "demo1", chatId: v.id, user: v.name, app: "choice", appName: "Choice", rs: 20, from: MATE, to: name, t: now, at: 0, status: "open" });
  return s;
}
function stateOf(name: string, k: string, now = Date.now()): State {
  const m = all();
  for (const [x, s] of m) if (now - s.used > 12 * 60 * MIN) m.delete(x);
  if (!m.has(k)) { if (m.size >= 100) m.delete([...m].sort((a, b) => a[1].used - b[1].used)[0][0]); m.set(k, fresh(name, now)); }
  const s = m.get(k)!; s.used = now;
  s.later.sort((a, b) => a.at - b.at);
  for (;;) { const i = s.later.findIndex(x => x.at <= now); if (i < 0) break; const [x] = s.later.splice(i, 1); x.run(x.at); }
  return s;
}

const upi = (s: State) => ({ sent: s.wallet.filter(m => m.kind === "pay").length, limit: s.banks * 20, banks: s.banks });
const balance = (s: State) => s.wallet.reduce((n, m) => n + m.amount, 0);
function duty(now: number) { const day = (t: number) => new Date(t + IST).toISOString().slice(0, 10); return { from: "09:30", to: "15:30", days: { [day(now)]: false, [day(now + 864e5)]: false } }; }
/** The invented user answers a few seconds after the trainee. */
function answer(s: State, u: U, now: number) {
  const line = u.says.length > 1 ? u.says.shift()! : u.says[0];
  if (line && u.status !== "done") s.later.push({ at: now + 6000, run: t => speak(s, u, line, t) });
}
function paid(s: State, u: U, app: string, payer: string, now: number, message: string, file = "training-paid") {
  u.trades[app] = "payment_sent"; u.status = "payment_sent"; u.campaign = app; u.by = payer; u.at = now; u.payer[app] = payer;
  say(s, u, "admin", "", now, file); if (message) say(s, u, "admin", message, now + 1);
  u.paidSays.forEach((x, i) => s.later.push({ at: now + 7000 + i * 6000, run: t => speak(s, u, x, t) }));
  if (u.pic) s.later.push({ at: now + 25000, run: t => speak(s, u, "pic:Share buy kar liya, ye dekho", t) });
}
const ok = (x: object) => NextResponse.json(x, { headers: privateJsonHeaders });
const rates = () => payRates().catch(() => PAY_RATES);

/** First line of every route an agent's app uses: null = a real login, go on as always. */
export async function training(req: Request): Promise<Response | null> {
  const who = await trainee();
  if (!who) return null;
  const url = new URL(req.url), path = url.pathname.replace(/^\/api\//, "").replace(/\/$/, ""), post = req.method === "POST";
  const b = post ? await req.json().catch(() => ({})) : {};
  return act(stateOf(who.name, who.key), path, post, b, url.searchParams, Date.now());
}

export async function act(s: State, path: string, post: boolean, b: any, q: URLSearchParams, now: number): Promise<Response> {
  const u = s.users.find(x => x.id === String(b.chatId || q.get("chatId") || ""));
  switch (path) {
    case "tq": {
      const r = await rates();
      const users = s.users.filter(x => x.owner === s.name).map(x => {
        const last = x.msgs[x.msgs.length - 1]; let out = -1; x.msgs.forEach((m: Msg, i: number) => { if (m.direction !== "in") out = i; });
        const lock = x.status === "done", lastIn = x.msgs.some(m => m.direction === "in");
        return { id: x.id, name: x.name, phone: x.phone, apps: x.apps, bonus: lastIn ? "step2" : "step1", tradeStatus: x.status, tradeStatusAt: x.at ? new Date(x.at).toISOString() : "", tradeStatusBy: x.by, tradeCampaign: x.campaign, trades: x.trades, last: lock || !last ? null : { text: last.text || "📷 Photo", direction: last.direction, time: last.time }, lastTime: last ? Date.parse(last.time) : 0, unread: lock ? 0 : x.msgs.length - 1 - out, assignedTo: s.name, ...(lock ? { locked: true } : {}) };
      }).sort((x, y) => Number(y.unread > 0) - Number(x.unread > 0) || y.lastTime - x.lastTime);
      const help = { todo: s.help.filter(h => h.status === "open" && h.to === s.name), mine: s.help.filter(h => h.from === s.name && h.status === "open") };
      return ok({ users, role: "member", month: "", serverTime: new Date(now).toISOString(), me: { name: s.name, target: 5, wallet: balance(s), low: Math.max(20, ...Object.values(r)), duty: duty(now), upi: upi(s), help } });
    }
    case "chats": return ok({ chats: {} });
    case "messages": return !u ? jsonError("User not found", 404) : u.status === "done" ? jsonError("Trade Done — ye chat band hai", 403) : ok({ chatId: u.id, messages: u.msgs });
    case "manual-reply": {
      const text = String(b.text || "").trim();
      if (!u) return jsonError("User not found", 404); if (u.status === "done") return jsonError("Trade Done — ye chat band hai", 403); if (u.owner !== s.name) return jsonError("Ye user kisi aur team member ko diya gaya hai", 403);
      if (!text || text.length > 4000) return jsonError("Message must be between 1 and 4000 characters");
      say(s, u, "admin", text, now); answer(s, u, now);
      return ok({ sent: true, logged: true, logError: "", messageId: String(s.seq), aiPaused: true, aiPausedNow: false });
    }
    case "send-photo": {
      if (!u || u.status === "done" || u.owner !== s.name) return jsonError("This chat is closed", 403);
      const f = keep(s, b); if (!f) return jsonError("Attach an image");
      say(s, u, "admin", String(b.caption || "").trim().slice(0, 1000), now, f); answer(s, u, now);
      return ok({ sent: true, logged: true, messageId: String(s.seq), fileId: f, aiPausedNow: false });
    }
    case "telegram-file": {
      const id = String(q.get("file_id") || ""), f = s.files.get(id);
      return new Response(new Uint8Array(f ? f.data : Buffer.from(TRADE_SAMPLE, "base64")), { headers: { "Content-Type": f ? f.type : "image/png", "Cache-Control": "private, no-store", "X-Content-Type-Options": "nosniff" } });
    }
    case "trade-templates": { const [r, l] = await Promise.all([rates(), getTemplates()]); return ok({ templates: l.map(t => ({ ...t, rs: r[t.key] || 0 })), wallet: { active: true, balance: balance(s) } }); }
    case "trade-payment": {
      const t = (await getTemplates()).find(x => x.key === String(b.template || "")), h = s.help.find(x => x.chatId === u?.id && x.to === s.name && x.status === "open");
      if (!u || (u.owner !== s.name && !h)) return jsonError("User not found", 404); if (u.status === "done") return jsonError("Trade Done — ye chat band hai", 403); if (!t) return jsonError("Choose an app");
      const own = Math.round(Number(b.amount)), rs = (await rates())[t.key] || (own > 0 && own <= 5000 ? own : 0);
      if (!rs) return jsonError(`${t.name} has no fixed amount. Enter the amount in the new app`, 409);
      if (balance(s) < rs) return jsonError(`Not enough money in your wallet. Balance ₹${balance(s)}, ${t.name} needs ₹${rs}. The admin has been informed`, 409);
      const f = keep(s, b); if (!f) return jsonError("Attach the payment screenshot");
      s.wallet.push({ t: now, member: s.name, kind: "pay", amount: -rs, app: t.key, chatId: u.id, user: u.name, note: "", by: s.name });
      paid(s, u, t.key, s.name, now, String(b.text || "").trim() || t.message, f);
      s.help.filter(x => x.chatId === u.id && x.app === t.key && x.status === "open").forEach(x => { x.status = "paid"; x.at = now; });
      if (h) { const r = await getRules().catch(() => cleanRules(null)); s.later.push({ at: now + 30000, run: at => { u.status = "done"; if (r.payer) s.earn.push(gain(s, u, t.key, r.payer, `Payment by you, trade by ${MATE}`, at)); } }); }
      return ok({ ok: true, status: "payment_sent", at: new Date(now).toISOString(), by: s.name, campaign: t.key, textSent: true, textError: "", saved: true, paid: rs, balance: balance(s), trades: u.trades });
    }
    case "trade-status": {
      const st = String(b.status ?? ""), app = normApp(b.app);
      if (!u || u.owner !== s.name) return jsonError("User not found", 404); if (u.status === "done") return jsonError("Trade Done — sirf admin badal sakta hai", 403); if (!["done", "not_interested", ""].includes(st)) return jsonError("Invalid status");
      if (st === "done") {
        const now2 = app ? [app] : Object.keys(u.trades), r = await getRules().catch(() => cleanRules(null));
        for (const a of now2) { if (u.trades[a] === "done") continue; u.trades[a] = "done"; const p = u.payer[a], mate = !!p && p !== s.name; s.earn.push(gain(s, u, a, mate ? r.trade - r.payer : r.trade, mate ? `Payment by ${p}, trade by you` : "", now)); }
        const o = overall(u.trades, app || u.campaign); u.status = o.status; u.campaign = o.campaign;
      } else { u.status = st; if (!st) { u.campaign = ""; if (app) u.trades[app] = "pending"; else for (const k of Object.keys(u.trades)) u.trades[k] = "pending"; } }
      u.at = u.status || st === "done" ? now : 0; u.by = u.status || st ? s.name : "";
      return ok({ ok: true, chatId: u.id, status: u.status, at: u.at ? new Date(u.at).toISOString() : "", by: u.by, campaign: u.campaign, trades: u.trades });
    }
    case "pay-help": {
      if (!post) return ok({ agents: [{ name: MATE, sent: 3, limit: 40 }], rs: (await rates())[String(q.get("app") || "")] || 0 });
      if (b.banks !== undefined) s.banks = Math.max(0, Math.min(10, Math.round(Number(b.banks)) || 0));
      else if (b.close) { const h = s.help.find(x => x.id === String(b.close) && x.status === "open"); if (!h) return jsonError("This request is not open any more", 409); h.status = "cancelled"; }
      else {
        const t = (await getTemplates()).find(x => x.key === String(b.app || "")); if (!u || !t || u.owner !== s.name || u.status === "done") return jsonError("Choose the app and the teammate");
        const h: Help = { id: now.toString(36), chatId: u.id, user: u.name, app: t.key, appName: t.name, rs: (await rates())[t.key] || 0, from: s.name, to: MATE, t: now, at: 0, status: "open" }; s.help.push(h);
        s.later.push({ at: now + 12000, run: at => { if (h.status !== "open") return; h.status = "paid"; h.at = at; paid(s, u, t.key, MATE, at, t.message); } });
      }
      return ok({ ok: true, upi: upi(s) });
    }
    case "wallet": { const spent = -s.wallet.filter(m => m.kind === "pay").reduce((n, m) => n + m.amount, 0); return ok({ name: s.name, active: true, balance: balance(s), givenToday: 5000, spentToday: spent, given: 5000, spent, lastAdd: s.born, rates: await rates(), moves: [...s.wallet].reverse() }); }
    case "earnings": if (q.get("range")) { // v8.6: everything of a practice login is from today
      const d = new Date(now + 5.5 * 3600 * 1000).toISOString().slice(0, 10), on = q.get("range") === "pay" ? q.get("from") !== "1" : d >= String(q.get("from")) && d <= String(q.get("to")), l = on ? s.earn : [], p = earnSum(l);
      return ok({ name: s.name, advance: 0, salary: 0, sent: [], from: q.get("range") === "pay" ? d : q.get("from"), to: q.get("range") === "pay" ? d : q.get("to"), p, days: l.length ? [{ day: d, ...p }] : [], moves: [...l].reverse() });
    }
    return ok({ name: s.name, now, ...totals(s.earn, now), moves: [...s.earn].reverse(), rules: await getRules().catch(() => cleanRules(null)), duty: duty(now), upi: upi(s) });
    case "duty": return ok(post ? { ok: true } : { name: s.name, now, ...duty(now) });
    case "bank": return post ? jsonError("Bank accounts are not saved in training", 400) : ok({ bank: null });
    case "payouts": return post ? jsonError("Not part of the training", 400) : ok({ month: { funds: 0, advance: 0, salary: 0, n: 0 }, list: [] });
    case "photo": return q.get("name") ? jsonError("No photo", 404) : post ? jsonError("Photos are not saved in training", 400) : ok({ photos: {} });
    default: return jsonError("Not part of the training", 400);
  }
}
const gain = (s: State, u: U, app: string, amount: number, note: string, t: number): Earn => ({ t, member: s.name, kind: "trade", amount, app, chatId: u.id, user: u.name, note, by: s.name });
/** A photo of the trainee: only in memory, the newest twelve. */
function keep(s: State, b: any): string {
  const d = String(b.imageBase64 || "").replace(/^data:[^,]*,/, "");
  if (!d || d.length > 4_000_000 || !/^[A-Za-z0-9+/=]+$/.test(d)) return "";
  const id = "training-" + (++s.seq); s.files.set(id, { type: /^image\/(jpeg|png|webp)$/.test(String(b.mimeType)) ? String(b.mimeType) : "image/jpeg", data: Buffer.from(d, "base64") });
  while (s.files.size > 12) s.files.delete(s.files.keys().next().value as string);
  return id;
}
