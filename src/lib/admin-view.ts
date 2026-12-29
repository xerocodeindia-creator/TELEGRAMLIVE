import { loadData, onAssigned, onTradeLaid, rangeFor, type Range } from "@/lib/admin-data";
import { buildAdmin } from "@/lib/admin-stats";
import { listMembers } from "@/lib/team";

// Speed (Ashish Team v5.0, 25 Dec 2026): the numbers of one range are worked out once per data read and kept, so
// Today / Yesterday / 7 days / Month and every list behind a number answer at once instead of ~200 ms of work each.
type View = ReturnType<typeof buildAdmin>;
const kept = new Map<string, { at: number; data: object; members: object; view: View }>();
const KEEP_MS = 20000;
onAssigned(() => kept.clear());
// A trade step only changes the ranges that reach today.
onTradeLaid(() => { const t = rangeFor("today").to; for (const k of [...kept.keys()]) if (k.split("|")[1] >= t) kept.delete(k); });

export async function adminView(r: Range, fresh = false): Promise<View> {
  const [d, members] = await Promise.all([loadData(r, fresh), listMembers()]);
  const key = r.from + "|" + r.to, hit = kept.get(key);
  if (hit && hit.data === d && hit.members === members && Date.now() - hit.at < KEEP_MS) return hit.view;
  const view = buildAdmin(d, r, members);
  if (kept.size > 12) kept.clear();
  kept.set(key, { at: Date.now(), data: d, members, view });
  return view;
}

/** Today, yesterday, 7 days and month in one answer: the app switches between them without asking again. */
export async function allRanges() {
  const out: Record<string, View["body"]> = {};
  for (const k of ["today", "yesterday", "7d", "month"]) out[k] = (await adminView(rangeFor(k))).body;
  return out;
}
