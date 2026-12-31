import type { Row } from "@/lib/n8n";
import { mapMessage } from "@/lib/mappers";
import { movedTo } from "@/lib/assign-patch";
import { sameName, type Session } from "@/lib/auth";

// Ashish Team v6.0 (25 Dec 2026): the list read already holds the last messages of every chat. They are shared here, so the app
// can get many chats at once and a chat opens with its messages already on the phone. Aarohi only.
export type SharedUser = { id: string; name?: string; assignedTo: string; tradeStatus: string; bonus: string; unread: number; lastTime: number; waitFrom?: number; trades?: Record<string, string> };
type Share = { byChat: Map<string, Row[]>; users: Map<string, SharedUser>; at: number };
const g = globalThis as unknown as { __chatShare?: Share };

/** `readAt`: when the read began, so a chat given to somebody during the read is not lost. */
export function shareChats(byChat: Map<string, Row[]>, users: SharedUser[], readAt = Date.now()) {
  g.__chatShare = { byChat, users: new Map(users.map(u => [u.id, u])), at: readAt };
}
/** Every user of the last read, with the owner he has now. */
export function sharedUsers(): SharedUser[] {
  const share = g.__chatShare;
  return share ? [...share.users.values()].map(u => { const to = movedTo(u.id, share.at); return to === undefined ? u : { ...u, assignedTo: to }; }) : [];
}

/** The last messages of one chat from the last read (server only). */
export const recentRows = (id: string): Row[] => g.__chatShare?.byChat.get(id) || [];

/** Same rules as opening the chat: a member gets only his own or not-given users, and no finished (Done) chat. */
export function recentChats(ids: string[], s: Session) {
  const share = g.__chatShare, out: Record<string, { chatId: string; messages: ReturnType<typeof mapMessage>[]; part: true }> = {};
  if (!share) return out;
  for (const id of ids) {
    const u = share.users.get(id), rows = share.byChat.get(id);
    if (!u || !rows?.length) continue;
    if (s.role === "member") {
      const owner = movedTo(id, share.at) ?? u.assignedTo;
      if ((owner && !sameName(owner, s.name)) || u.tradeStatus === "done") continue;
    }
    out[id] = { chatId: id, messages: [...rows].sort((a, b) => Number(a.id) - Number(b.id)).map(mapMessage).filter(m => m.chatId === id), part: true };
  }
  return out;
}
