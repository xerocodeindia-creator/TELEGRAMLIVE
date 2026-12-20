// Shared client-side types and formatting helpers for the dashboard.
import { IS_AISHA } from "@/lib/brand";

export type Msg = {
  id: number;
  chatId: string;
  name: string;
  direction: "in" | "bot" | "admin";
  type: string;
  text: string;
  fileId: string;
  time: string;
  status: string;
  /** Telegram message_id (per-chat, increases in the real chat order). */
  tgId?: number;
  local?: "sending" | "failed";
  tempKey?: string;
};

export type ClientRow = {
  id: string;
  name: string;
  phone: string;
  flowStep: string;
  currentTask: string;
  proofStatus: string;
  completed: string[];
  /** Aisha: tasks skipped because the user already had that account. */
  skipped?: string[];
  /** Aarohi: "v3" = Angel → Choice → HDFC SKY (new users from 28 Nov 2026); otherwise Task 3 is Bajaj. */
  taskOrder?: string;
  /** Aisha: bonus campaign stage ("step1" / "step2"); "" = not in the campaign. */
  bonus?: string;
  updatedAt: string;
  t1: string;
  t2: string;
  t3: string;
};

export type Controls = { global: { paused: boolean; at: string }; users: Record<string, { paused: boolean; noKyc: boolean; humanReply?: boolean }> };

export type Chat = {
  id: string;
  name: string;
  phone: string;
  client?: ClientRow;
  paused: boolean;
  noKyc: boolean;
  /** Paused automatically because an admin replied from the dashboard. */
  humanReply: boolean;
  last?: Msg;
  lastTime: number;
  unread: number;
  stage: Stage;
  /** Task 1 link already sent (has a task stage, or a Task 1/2/3 link message is in the log). */
  qualified: boolean;
  /** IST days (YYYY-MM-DD) on which this chat had any message or progress update. */
  days: Set<string>;
};

export type Stage = { key: "onboarding" | "t1" | "t2" | "t3" | "done"; short: string; label: string; index: number };

// Display order. Aisha (20 Dec 2026): Angel One → Choice → Stocko. IDs stay tied to the app, not the position.
export const TASKS = IS_AISHA
  ? ([
      { id: "task_1_angel_one", name: "Angel One", short: "T1" },
      { id: "task_2_choice_finx", name: "Choice", short: "T2" },
      { id: "task_3", name: "Stocko", short: "T3" },
    ] as const)
  : ([
      { id: "task_1_angel_one", name: "Angel One", short: "T1" },
      { id: "task_2_choice_finx", name: "Choice FinX", short: "T2" },
      { id: "task_3", name: "Bajaj / HDFC", short: "T3" },
    ] as const);

/** Task name for one client: Aarohi v3 users have HDFC SKY in the Task 3 slot. */
export const taskNameFor = (i: number, c?: ClientRow): string => {
  if (IS_AISHA) return TASKS[i].name;
  // v4 (6 Dec 2026): 5paisa Alpha sits in the Task 2 slot (user does it first), HDFC SKY in Task 3.
  if (c?.taskOrder === "v4") return TASKS[i].id === "task_2_choice_finx" ? "5paisa Alpha" : TASKS[i].id === "task_3" ? "HDFC SKY" : TASKS[i].name;
  return TASKS[i].id === "task_3" && c?.taskOrder === "v3" ? "HDFC SKY" : TASKS[i].name;
};

/** How a task is named on screen: Aisha uses the app name, because the order differs per user. */
export const taskTitle = (i: number) => (IS_AISHA ? TASKS[i].name : `Task ${i + 1}`);
const stageLabel = (i: number) => (IS_AISHA ? TASKS[i].name : `Task ${i + 1} · ${TASKS[i].name}`);
const taskPos = (id: string) => TASKS.findIndex(t => t.id === id);

export function stageOf(c?: ClientRow): Stage {
  if (!c) return { key: "onboarding", short: "New", label: "Onboarding", index: -1 };
  const done = c.completed || [];
  if (c.currentTask === "completed" || c.flowStep === "all_tasks_completed" || done.includes("task_3")) return { key: "done", short: "Done", label: "All tasks done", index: 3 };
  if (c.currentTask === "task_3" || /^task_3/.test(c.flowStep)) return { key: "t3", short: IS_AISHA ? "3rd" : "T3", label: !IS_AISHA && c.taskOrder === "v3" ? "Task 3 · HDFC SKY" : stageLabel(taskPos("task_3")), index: taskPos("task_3") };
  if (c.currentTask === "task_2_choice_finx" || /^task_2/.test(c.flowStep)) return { key: "t2", short: IS_AISHA ? "Choice" : "T2", label: stageLabel(taskPos("task_2_choice_finx")), index: taskPos("task_2_choice_finx") };
  if (c.currentTask === "task_1_angel_one" || /^task_1/.test(c.flowStep)) return { key: "t1", short: IS_AISHA ? "Angel" : "T1", label: stageLabel(taskPos("task_1_angel_one")), index: taskPos("task_1_angel_one") };
  return { key: "onboarding", short: "New", label: "Onboarding", index: -1 };
}

const TZ = "Asia/Kolkata";
export const ms = (iso: string) => { const t = Date.parse(iso); return Number.isFinite(t) ? t : 0; };
export function timeOf(iso: string) {
  const t = ms(iso);
  return t ? new Date(t).toLocaleTimeString("en-IN", { hour: "numeric", minute: "2-digit", hour12: true, timeZone: TZ }) : "";
}
/** Chat order: by second, then Telegram message id (true order inside the chat), then log row id. */
type Ordered = { time: string; id: number; tgId?: number };
export function msgCmp(a: Ordered, b: Ordered) {
  const ta = Math.floor(ms(a.time) / 1000), tb = Math.floor(ms(b.time) / 1000);
  if (ta !== tb) return ta - tb;
  const ga = a.tgId || 0, gb = b.tgId || 0;
  if (ga && gb && ga !== gb) return ga - gb;
  return a.id - b.id;
}
export function dayKey(t: number) { return new Date(t).toLocaleDateString("en-CA", { timeZone: TZ }); }
export function dayLabel(t: number) {
  const k = dayKey(t);
  const now = Date.now();
  if (k === dayKey(now)) return "Today";
  if (k === dayKey(now - 86400000)) return "Yesterday";
  return new Date(t).toLocaleDateString("en-IN", { day: "numeric", month: "short", year: "numeric", timeZone: TZ });
}
export function listTime(t: number) {
  if (!t) return "";
  const k = dayKey(t);
  if (k === dayKey(Date.now())) return new Date(t).toLocaleTimeString("en-IN", { hour: "numeric", minute: "2-digit", hour12: true, timeZone: TZ });
  if (k === dayKey(Date.now() - 86400000)) return "Yesterday";
  return new Date(t).toLocaleDateString("en-IN", { day: "2-digit", month: "2-digit", timeZone: TZ });
}
export function fullDate(iso: string) {
  const t = ms(iso);
  return t ? new Date(t).toLocaleString("en-IN", { day: "numeric", month: "short", hour: "numeric", minute: "2-digit", hour12: true, timeZone: TZ }) : "";
}

export function initials(name: string) {
  const parts = name.replace(/[^\p{L}\p{N} ]/gu, " ").trim().split(/\s+/).filter(Boolean);
  return ((parts[0]?.[0] || "?") + (parts[1]?.[0] || "")).toUpperCase();
}
const AVATAR_COLORS = ["#e17076", "#7bc862", "#e5a64e", "#65aadd", "#a695e7", "#ee7aae", "#6ec9cb", "#faa774"];
export function avatarColor(id: string) {
  let h = 0;
  for (const ch of id) h = (h * 31 + ch.charCodeAt(0)) >>> 0;
  return AVATAR_COLORS[h % AVATAR_COLORS.length];
}

export function isMedia(m: Msg) { return Boolean(m.fileId) || m.type === "photo" || m.type === "document"; }
export function preview(m?: Msg) {
  if (!m) return "No messages yet";
  const who = m.direction === "admin" ? "You: " : m.direction === "bot" ? "Bot: " : "";
  if (isMedia(m) && !m.text) return who + "📷 Photo";
  if (!m.text && m.type !== "text") return who + `🎙️ ${m.type}`;
  return who + (isMedia(m) ? "📷 " : "") + m.text.replace(/\s+/g, " ");
}

export function readStore(): Record<string, number> {
  try { return JSON.parse(localStorage.getItem("aarohi_read_v2") || "{}"); } catch { return {}; }
}
export function writeStore(v: Record<string, number>) {
  try { localStorage.setItem("aarohi_read_v2", JSON.stringify(v)); } catch {}
}
