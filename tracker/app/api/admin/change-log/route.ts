// 18 Dec 2026: link change history (who-what-when of destination links and short links). Read only.
import {NextResponse} from "next/server";
import {q,requireAdmin} from "@/lib/db";
export const runtime="nodejs";
export async function GET(request:Request){
 if(!requireAdmin(request))return NextResponse.json({error:"Please sign in."},{status:401});
 try{
  const form_id=new URL(request.url).searchParams.get("form_id")||"";
  const rows=form_id
   ?await q("select c.id,c.form_id,f.name as form_name,f.slug,c.entity,c.field,c.old_value,c.new_value,c.changed_at from change_log c left join forms f on f.id=c.form_id where c.form_id=$1 order by c.changed_at desc limit 500",[form_id])
   :await q("select c.id,c.form_id,f.name as form_name,f.slug,c.entity,c.field,c.old_value,c.new_value,c.changed_at from change_log c left join forms f on f.id=c.form_id order by c.changed_at desc limit 500");
  return NextResponse.json({changes:rows});
 }catch(e){return NextResponse.json({error:e instanceof Error?e.message:"Could not load history."},{status:500})}
}
