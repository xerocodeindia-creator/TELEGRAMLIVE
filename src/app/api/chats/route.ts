import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { IS_AISHA } from "@/lib/brand";
import { recentChats } from "@/lib/chat-share";

export const dynamic = "force-dynamic";

// v6.0: ?ids=1,2,3 (up to 60) → the last messages of these chats from the server's memory (no n8n read).
export async function GET(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (IS_AISHA) return jsonError("Not available", 404);
  const s = await getSession();
  if (!s) return jsonError("Unauthorized", 401);
  const ids = String(new URL(req.url).searchParams.get("ids") || "").split(",").filter(x => /^\d{1,24}$/.test(x)).slice(0, 60);
  return NextResponse.json({ chats: recentChats(ids, s) }, { headers: privateJsonHeaders });
}
