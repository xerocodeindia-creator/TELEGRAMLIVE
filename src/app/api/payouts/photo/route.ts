import { training } from "@/lib/training";
import { getSession, jsonError } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { payoutPhoto } from "@/lib/payouts";

export const dynamic = "force-dynamic";
/** v8.4: ?id= → the screenshot of one payment. The admin sees all, an agent only his own. */
export async function GET(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession(true);
  if (!s) return jsonError("Unauthorized", 401);
  if (s.role !== "master" && (s.role !== "member" || !s.name)) return jsonError("Not available", 403);
  try {
    const p = await payoutPhoto(String(new URL(req.url).searchParams.get("id") || "").slice(0, 60), s.role === "master" ? "" : s.name);
    return p ? new Response(new Uint8Array(p), { headers: { "Content-Type": "image/jpeg", "Cache-Control": "private, no-store", "X-Content-Type-Options": "nosniff" } }) : jsonError("No photo", 404);
  } catch { return jsonError("Could not load, try again", 502); }
}
