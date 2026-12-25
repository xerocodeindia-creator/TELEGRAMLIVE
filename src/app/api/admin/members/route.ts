import { NextResponse } from "next/server";
import { getSession, jsonError, privateJsonHeaders } from "@/lib/auth";
import { listMembers, setTarget } from "@/lib/team";

export const dynamic = "force-dynamic";

export async function GET() {
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  return NextResponse.json({ members: await listMembers(true) }, { headers: privateJsonHeaders });
}

// { name, target } — daily trade-done target for a team member.
export async function POST(req: Request) {
  const s = await getSession();
  if (!s || s.role !== "master") return jsonError("Admin only", 403);
  const b = await req.json().catch(() => ({}));
  const name = String(b.name || "").replace(/\s+/g, " ").trim().slice(0, 40);
  if (!name) return jsonError("Enter a name");
  await setTarget(name, Number(b.target) || 0);
  return NextResponse.json({ ok: true }, { headers: privateJsonHeaders });
}
