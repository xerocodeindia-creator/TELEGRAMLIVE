// Ashish Team v5.0 (25 Dec 2026): users just given / transferred. The chat list answers from its kept copy, so the new
// owner is laid over it until the next read brings it from the table.
const moved = new Map<string, { to: string; at: number }>();
export function noteMoved(ids: string[], to: string) { const at = Date.now(); for (const id of ids) moved.set(id, { to, at }); }
/** The new owner when the move happened after `readAt`, else undefined. */
export function movedTo(id: string, readAt: number): string | undefined { const m = moved.get(id); return m && m.at >= readAt ? m.to : undefined; }
export const hasMoves = (readAt: number) => { for (const m of moved.values()) if (m.at >= readAt) return true; return false; };
