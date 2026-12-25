import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { requireAdmin, jsonError, privateJsonHeaders , reqHost } from "@/lib/auth";
import { waitUntil } from "@vercel/functions";
import { memberGate } from "@/lib/team";
import { sendTelegramPhoto, logAdminPhoto, pauseAfterHumanReply } from "@/lib/n8n";

export const dynamic = "force-dynamic";
export const runtime = "nodejs";

// Admin sends a photo (+ optional caption) to one user from the chat.
// Same rules as a text reply: logged in the history and the user is handed over to humans.
export async function POST(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (!(await requireAdmin())) return jsonError("Unauthorized", 401);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);

  const body = await req.json().catch(() => ({}));
  const chatId = String(body.chatId || "").trim();
  const caption = String(body.caption || "").replace(/\r\n/g, "\n").trim();
  const imageBase64 = String(body.imageBase64 || "").replace(/^data:[^,]*,/, "");
  const mimeType = /^image\/(jpeg|png|webp)$/.test(String(body.mimeType || "")) ? String(body.mimeType) : "image/jpeg";
  if (!/^\d{1,24}$/.test(chatId)) return jsonError("Invalid Telegram chat ID");
  const gate = await memberGate(chatId); // Ashish Team: other member's user / Done user → refused
  if (gate) return jsonError(gate, 403);
  if (caption.length > 1000) return jsonError("Keep the caption under 1000 characters");
  if (!imageBase64 || !/^[A-Za-z0-9+/=]+$/.test(imageBase64)) return jsonError("Attach an image");
  if (imageBase64.length > 4_000_000) return jsonError("The image is too big");

  let result: any;
  try {
    result = await sendTelegramPhoto(chatId, imageBase64, mimeType, caption);
  } catch (error) {
    return NextResponse.json({ error: "Photo not sent", detail: error instanceof Error ? error.message : "" }, { status: 502, headers: privateJsonHeaders });
  }
  const messageId = String(result?.message_id || "");
  const fileId = String(result?.file_id || "");

  // Saved to history and AI paused after the response (see manual-reply).
  waitUntil(Promise.all([
    logAdminPhoto(chatId, caption, fileId, messageId).catch(() => undefined),
    pauseAfterHumanReply(chatId).catch(() => undefined),
  ]));
  return NextResponse.json({ sent: true, logged: true, messageId, fileId, aiPausedNow: false }, { headers: privateJsonHeaders });
}
