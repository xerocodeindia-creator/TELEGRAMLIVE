// Claude accounts connected to the tracker (Settings tab): list and disconnect.
import {NextResponse} from "next/server";
import {q,requireAdmin} from "@/lib/db";
export const runtime="nodejs";
export async function GET(request:Request){if(!requireAdmin(request))return NextResponse.json({error:"Please sign in."},{status:401});try{return NextResponse.json({sessions:await q("select id,created_at,last_used_at from mcp_sessions where refreshed_at>now()-interval '90 days' order by created_at desc")})}catch(e){return NextResponse.json({error:e instanceof Error?e.message:"Could not load."},{status:500})}}
export async function DELETE(request:Request){if(!requireAdmin(request))return NextResponse.json({error:"Please sign in."},{status:401});try{const {id}=await request.json();await q("delete from mcp_sessions where id=$1",[String(id||"")]);return NextResponse.json({ok:true})}catch(e){return NextResponse.json({error:e instanceof Error?e.message:"Could not disconnect."},{status:500})}}
