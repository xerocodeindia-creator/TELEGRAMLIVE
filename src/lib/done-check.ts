import { execFile } from "node:child_process";
import { history, upToDate } from "@/lib/tq-live";
import { mapMessage } from "@/lib/mappers";
import { n8nConfig, findByColumn, readRows, upsertByClientId } from "@/lib/n8n";
import { REVENUE_TABLE } from "@/lib/revenue";
import { raise } from "@/lib/alerts";
import { APP_NAME } from "@/lib/trade-apps";
import { readScreen, type Screen } from "@/lib/screen-read";

// v8.9 (1 Jan 2027, the admin): an agent's Done in Angel or Choice needs a screenshot of a finished order of that same app in the chat.
// The server reads the client's newest photos itself (tesseract in the image), so it costs nothing and works without OpenAI.
// One trade counts in its own app only: a Choice screenshot can never close Angel, whatever was pressed before.
export const CHECKED = ["angel", "choice"];
const AT_MOST = 9, IST = "Asia/Kolkata";
type Shot = { id: number; at: string; screen: Screen | null };
export type Block = { code: string; title: string; why: string; steps: string[]; app: string; other: string; fileId: string };
const g = globalThis as unknown as { __shots?: Map<number, Screen>; __ocr?: { on: number; wait: (() => void)[] }; __asks?: Ask[]; __askRun?: Promise<unknown> };
const shots = () => (g.__shots ||= new Map());

/** At most two readers at once, so the rest of the server stays quick. */
async function slot<T>(f: () => Promise<T>): Promise<T> {
  const s = (g.__ocr ||= { on: 0, wait: [] });
  if (s.on >= 2) await new Promise<void>(ok => s.wait.push(ok)); else s.on++;
  try { return await f(); } finally { const n = s.wait.shift(); if (n) n(); else s.on--; }
}
function run(cmd: string, args: string[], input: Buffer): Promise<Buffer> {
  return new Promise((ok, no) => {
    const p = execFile(cmd, args, { encoding: "buffer", maxBuffer: 64 * 1024 * 1024, timeout: 15000, env: { ...process.env, OMP_THREAD_LIMIT: "1" } }, (e, out) => e ? no(e) : ok(out as unknown as Buffer));
    p.stdin?.on("error", () => undefined); p.stdin?.end(input);
  });
}
const text = async (img: Buffer) => (await run("tesseract", ["-", "-", "-l", "eng", "--psm", "11"], img)).toString("utf8");
async function read(img: Buffer): Promise<Screen> {
  const a = readScreen(await text(img)); if (a.done || a.orders.length) return a;
  if (a.app && (a.form || a.scheduled || a.rejected)) return a;
  // Small or taken with a camera: once more, twice as big.
  const big = await run("convert", ["-", "-colorspace", "Gray", "-resize", "200%", "-depth", "8", "png:-"], img).catch(() => null); if (!big) return a;
  const b = readScreen(await text(big)); return b.done || b.orders.length || !a.app ? b : a;
}
async function photo(fileId: string): Promise<Buffer> {
  const { baseUrl, proxySecret } = n8nConfig();
  const r = await fetch(`${baseUrl}/webhook/telegram-image-proxy-${proxySecret}`, { method: "POST", headers: { "Content-Type": "application/json", Accept: "image/*" }, body: JSON.stringify({ file_id: fileId }), cache: "no-store", signal: AbortSignal.timeout(15000) });
  if (!r.ok || !String(r.headers.get("content-type")).startsWith("image/")) throw new Error("photo " + r.status);
  return Buffer.from(await r.arrayBuffer());
}
/** One photo read with other rules (account screenshots). Read a second time, twice as big, when the first try says nothing. */
export async function readShot<T>(fileId: string, rules: (text: string) => T, enough: (x: T) => boolean): Promise<T> {
  const img = await photo(fileId);
  return slot(async () => {
    const a = rules(await text(img)); if (enough(a)) return a;
    const big = await run("convert", ["-", "-colorspace", "Gray", "-resize", "200%", "-depth", "8", "png:-"], img).catch(() => null);
    return big ? rules(await text(big)) : a;
  });
}
async function screenOf(id: number, fileId: string): Promise<Screen | null> {
  const m = shots(), had = m.get(id); if (had) return had;
  for (let i = 0; i < 2; i++) try {
    const img = await photo(fileId), s = await slot(() => read(img));
    m.set(id, s); if (m.size > 4000) m.delete(m.keys().next().value as number); return s;
  } catch (e) { console.log(`[done-check] photo ${id}: ${e instanceof Error ? e.message.slice(0, 120) : e}`); }
  return null;
}

const other = (app: string) => app === "angel" ? "choice" : "angel";
const clock = (t: string) => { const d = Date.parse(t); return d ? new Date(d).toLocaleString("en-IN", { timeZone: IST, day: "numeric", month: "short", hour: "numeric", minute: "2-digit", hour12: true }) : ""; };
const GOOD: Record<string, string> = { angel: "Orders > Executed must show 1/1, 2/2 or 1/2. The first number must not be 0.", choice: "Orders > Executed must show Qty 1/1, or Position must show Qty 1. The first number must not be 0." };
const AGAIN = "Get a new screenshot of that page in this chat, then press Done again.";

/** Pure: what to tell the agent. Empty = the trade is fine. */
export function judge(app: string, list: Shot[], files: Map<number, string> = new Map()): Block | null {
  const N = APP_NAME[app], O = other(app), on = APP_NAME[O], seen = list.filter((s): s is Shot & { screen: Screen } => !!s.screen);
  if (seen.some(s => s.screen.app === app && s.screen.done)) return null;
  const mk = (code: string, title: string, why: string, steps: string[], s?: Shot): Block => ({ code, title, why, steps, app, other: code === "wrong_app" ? O : "", fileId: s ? files.get(s.id) || "" : "" });
  if (!list.length) return mk("no_photo", `No ${N} screenshot`, "The client has not sent any screenshot in this chat.", [`Ask the client for the ${N} order screenshot, sent as a photo.`, GOOD[app], "Then press Done again."]);
  if (!seen.length) return mk("try_again", "Could not check the screenshot", "The photo did not open just now. The trade is not marked Done yet.", ["Wait one minute and press Done again.", "If it happens again, tap Ask admin."]);
  const mine = seen.filter(s => s.screen.app === app), at = (s: Shot) => clock(s.at) ? ` (photo of ${clock(s.at)})` : "";
  const wait = mine.find(s => s.screen.scheduled || s.screen.orders.length || s.screen.rejected || s.screen.form);
  if (wait) {
    const s = wait.screen, o = s.orders[0], n = o ? `${o.filled}/${o.total}` : "", sell = o?.side === "sell" ? "sold" : "bought";
    if (s.scheduled) return mk("scheduled", `${N} trade is not complete`, `The order is only scheduled${n ? `, it shows ${n}` : ""}. Nothing was bought yet${at(wait)}.`, [`It goes through only after the client's ${N} account is active and the market is open.`, "Check the order again then.", GOOD[app], AGAIN], wait);
    if (s.rejected) return mk("rejected", `${N} order was rejected`, `The order did not go through${n ? `, it shows ${n}` : ""}${at(wait)}.`, [s.rejected === "money" ? "Not enough money in the account. Check that the payment reached the client and was added to Funds." : "Read the reason on the order with the client.", "Place the order again: Delivery, quantity 1 or 2, Market (not Limit).", GOOD[app], AGAIN], wait);
    if (o) return mk("pending", `${N} trade is not complete`, `The screenshot shows ${n}. The first number is 0, so nothing was ${sell} yet${at(wait)}.`, app === "angel"
      ? ["Client opens Angel One > Orders > Pending.", "Tap CONVERT TO MARKET on the order, then tap CONFIRM.", "Open the Executed tab. " + GOOD.angel.replace("Orders > Executed", "It"), AGAIN]
      : ["Client opens Choice > Orders > Pending.", "Cancel the pending order and buy again with Market (not Limit).", GOOD.choice, AGAIN], wait);
    return mk("form", `${N} order is not placed yet`, `The screenshot is only the buy page. The order was not placed${at(wait)}.`, ["Choose Delivery, quantity 1 or 2, Market (not Limit).", app === "angel" ? "Tap PLACE BUY ORDER." : "Tap Buy, then Confirm.", GOOD[app], AGAIN], wait);
  }
  if (seen.length < list.length) return mk("try_again", "Could not check every screenshot", "A photo did not open just now. The trade is not marked Done yet.", ["Wait one minute and press Done again.", "If it happens again, tap Ask admin."]);
  const wrong = seen.find(s => s.screen.app === O && s.screen.done);
  if (wrong) return mk("wrong_app", `This trade is in ${on}, not ${N}`, `You did the trade in ${on}, but you are pressing Done in ${N}${at(wrong)}.`, [`Press Done and choose ${on}.`, `${N} can be Done only after a separate trade in ${N}.`, `If the ${N} trade is also done, get its screenshot in this chat, then press Done in ${N}.`], wrong);
  return mk("no_order", `No finished ${N} trade found`, `No photo in this chat shows a finished ${N} order.`, [`Ask the client to open ${N} and send the order page as a clear screenshot.`, GOOD[app], "Then press Done again."], mine[0]);
}

type Pic = { id: number; fileId: string; time: string };
async function look(app: string, pics: Pic[]): Promise<{ res: Block | null; n: number }> {
  const files = new Map(pics.map(m => [m.id, m.fileId])), list: Shot[] = [];
  let res = judge(app, []);
  for (let i = 0; i < pics.length; i += 3) {
    list.push(...await Promise.all(pics.slice(i, i + 3).map(async m => ({ id: m.id, at: m.time, screen: await screenOf(m.id, m.fileId) }))));
    res = judge(app, list, files); if (!res) break;
  }
  return { res, n: list.length };
}
const newest = (l: ReturnType<typeof mapMessage>[]): Pic[] => l.filter(m => m.direction === "in" && m.fileId && m.type === "photo").sort((a, b) => b.id - a.id).slice(0, AT_MOST);
/** since: after a rejection only newer screenshots count. */
export async function checkDone(chatId: string, app: string, since = 0): Promise<Block | null> {
  const fresh = (l: Pic[]) => since ? l.filter(p => Date.parse(p.time) > since) : l;
  const t0 = Date.now(); await upToDate().catch(() => undefined);
  let pics = fresh(newest(await history(chatId, 150))), r = await look(app, pics);
  if (r.res) { // never stop anybody because of an old copy: the table itself is asked too
    const f = (columnName: string, value: string) => ({ columnName, condition: "eq", value });
    const rows = await readRows(n8nConfig().tables.messages, { max: AT_MOST, pageSize: AT_MOST, sortBy: "id:desc", filter: { type: "and", filters: [f("chat_id", chatId), f("message_type", "photo"), f("direction", "inbound")] } }).catch(() => []);
    const now = fresh(newest(rows.map(mapMessage))); if (now.length && (now[0].id > (pics[0]?.id || 0) || now.length > pics.length)) { pics = now; r = await look(app, pics); }
  }
  console.log(`[done-check] ${chatId} ${app}: ${r.res ? r.res.code : "ok"} photos=${r.n}/${pics.length} ${Date.now() - t0} ms`);
  return r.res;
}

// ---------- Ask admin ----------
/** An agent asks the admin to look. When the admin himself then presses Done, the trade counts for the agent who asked. */
export type Ask = { chatId: string; app: string; by: string; at: number; why: string; user: string; end?: number };
const ROW = "done_asks", KEEP = 4 * 86400000;
async function asks(): Promise<Ask[]> {
  if (!g.__asks) { const r = await findByColumn(REVENUE_TABLE, "client_id", ROW); try { const l = r ? JSON.parse(String(r.value)) : []; g.__asks = Array.isArray(l) ? l : []; } catch { g.__asks = []; } }
  return g.__asks!;
}
const line = <T,>(f: () => Promise<T>): Promise<T> => { const p = (g.__askRun || Promise.resolve()).catch(() => undefined).then(f); g.__askRun = p.catch(() => undefined); return p; };
const save = async (l: Ask[]) => { const n = l.filter(a => Date.now() - a.at < KEEP).slice(-300); await upsertByClientId(REVENUE_TABLE, ROW, { value: JSON.stringify(n), updated_by: "server" }); g.__asks = n; };
export const askAdmin = (a: Omit<Ask, "at">) => line(async () => {
  const l = await asks(), had = l.find(x => !x.end && x.chatId === a.chatId && x.app === a.app && Date.now() - x.at < KEEP);
  if (had && had.by === a.by && Date.now() - had.at < 10 * 60000) return false;
  await save([...l.filter(x => x !== had), { ...a, at: Date.now() }]);
  await raise(`ask:${a.chatId}:${a.app}:${Date.now()}`, `${a.by} asks about a trade`, `${a.user} (${a.app ? APP_NAME[a.app] : ""}): ${a.why} If the trade is fine, open the chat and press Done yourself. It counts for ${a.by}.`, false);
  return true;
});
/** The open question for this trade, closed by the admin's own Done. */
export const askedBy = (chatId: string, app: string) => line(async () => {
  const l = await asks(), a = l.find(x => !x.end && x.chatId === chatId && x.app === app && Date.now() - x.at < KEEP); if (!a) return "";
  await save(l.map(x => x === a ? { ...a, end: Date.now() } : x)); return a.by;
});
