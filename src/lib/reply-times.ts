/** Last message each bonus user sent (ms). Filled by /api/tq (runs every few minutes from the keep-warm ping), read by the
 *  admin numbers: "Replied" means a real message came after the bonus message, whatever bonus_status says (24 Dec 2026). */
export const lastReply = new Map<string, number>();
export function noteReply(id: string, t: number) { if (t > (lastReply.get(id) || 0)) lastReply.set(id, t); }
