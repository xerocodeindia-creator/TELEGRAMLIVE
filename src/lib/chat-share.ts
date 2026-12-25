import type { Row } from "@/lib/n8n";
import { mapMessage } from "@/lib/mappers";
import { movedTo } from "@/lib/assign-patch";
import { sameName, type Session } from "@/lib/auth";

// Ashish Team v6.0 (25 Dec 2026): the list read already holds the last messages of every chat. They are shared here, so the app
// can get many chats at once and a chat opens with its messages already on the phone. Aarohi only.
type User = { id: string; assignedTo: string; tradeStatus: string };
type Share = { byChat: Map<string, Row[]>; users: Map<string, User>; at: number };
const g = globalThis as unknown as { __chatShare?: Share };

export function shareChats(byChat: Map<string, Row[]>, users: User[]) {
  g.__chatShare = { byChat, users: new Map(users.map(u => [u.id, u])), at: Date.now() };
}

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
