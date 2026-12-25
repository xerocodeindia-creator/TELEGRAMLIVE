import { NextResponse } from "next/server";
import { requireMaster, jsonError, privateJsonHeaders } from "@/lib/auth";
import { listTransfers } from "@/lib/transfer-log";

export const dynamic = "force-dynamic";
export async function GET() {
  if (!(await requireMaster())) return jsonError("Admin only", 403);
  try { return NextResponse.json({ transfers: await listTransfers() }, { headers: privateJsonHeaders }); }
  catch (e) { return NextResponse.json({ error: e instanceof Error ? e.message : "error" }, { status: 502, headers: privateJsonHeaders }); }
}
