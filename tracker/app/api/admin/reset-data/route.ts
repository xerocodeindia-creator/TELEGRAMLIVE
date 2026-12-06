import {NextResponse} from "next/server";
import {db,requireAdmin} from "@/lib/db";
export const runtime="nodejs";
/** Permanently clears the workspace: links, leads, clicks, and campaign forms. */
export async function POST(request:Request){
 if(!requireAdmin(request))return NextResponse.json({error:"Please sign in to continue."},{status:401});
 const c=await db().connect();
 try{
  await c.query("begin");
  const links=await c.query("delete from tracking_links");const leads=await c.query("delete from leads");const clicks=await c.query("delete from clicks");const forms=await c.query("delete from forms");
  await c.query("commit");
  return NextResponse.json({success:true,deleted:{tracking_links:links.rowCount||0,leads:leads.rowCount||0,clicks:clicks.rowCount||0,forms:forms.rowCount||0}});
 }catch(e){await c.query("rollback").catch(()=>{});return NextResponse.json({error:e instanceof Error?e.message:"Could not clear the workspace."},{status:500})}
 finally{c.release()}
}
