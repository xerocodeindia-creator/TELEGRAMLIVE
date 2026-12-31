import { training } from "@/lib/training";
import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders, reqHost } from "@/lib/auth";
import { PHOTOS_ON, photoKey, photoVersions, photos, savePhoto } from "@/lib/photos";

export const dynamic = "force-dynamic";
export const runtime = "nodejs";

// v6.0: profile photos. GET ?name= → the picture, GET → { photos: {name: version} }, POST { imageBase64 } sets MY photo ("" removes it).
export async function GET(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (!PHOTOS_ON) return jsonError("Not available", 404);
  if (!(await getSession(true))) return jsonError("Unauthorized", 401);
  const name = new URL(req.url).searchParams.get("name");
  if (!name) return NextResponse.json({ photos: await photoVersions() }, { headers: privateJsonHeaders });
  const p = (await photos()).get(photoKey(name));
  if (!p) return jsonError("No photo", 404);
  return new Response(new Uint8Array(Buffer.from(p.data, "base64")), { headers: { "Content-Type": "image/jpeg", "Cache-Control": "private, no-store", "X-Content-Type-Options": "nosniff" } });
}

export async function POST(req: Request) {
  const practice = await training(req); if (practice) return practice;
  if (!PHOTOS_ON) return jsonError("Not available", 404);
  const s = await getSession(true);
  if (!s) return jsonError("Unauthorized", 401);
  const origin = req.headers.get("origin");
  if (origin && new URL(origin).host.toLowerCase() !== reqHost(req)) return jsonError("Cross-origin request denied", 403);
  // Members change only their own photo: the name comes from the login, never from the request.
  const me = s.role === "master" ? "@admin" : s.name;
  if (!me || s.role === "web") return jsonError("Login with your own ID first", 403);
  const b = await req.json().catch(() => ({})), img = String(b.imageBase64 || "");
  if (img.length > 400_000) return jsonError("Photo is too big");
  if (img && (!/^[A-Za-z0-9+/=]+$/.test(img) || !img.startsWith("/9j/"))) return jsonError("Choose a photo");
  try { await savePhoto(me, img); } catch (e) { return NextResponse.json({ error: "Photo not saved", detail: e instanceof Error ? e.message : "" }, { status: 502, headers: privateJsonHeaders }); }
  return NextResponse.json({ ok: true, photos: await photoVersions() }, { headers: privateJsonHeaders });
}
