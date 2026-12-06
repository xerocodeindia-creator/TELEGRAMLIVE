import {NextResponse} from "next/server";
import {db,requireAdmin} from "@/lib/db";
export const runtime="nodejs";
export const maxDuration=300;
// One-time copy from the old formtraceker (Vercel) through its own admin API: campaigns, short links and all leads.
// Body: { url: "https://formtraceker.vercel.app", password: "<old admin password>", dryRun?: true }
// Old clicks are only available there as one overall total, so clicks are not copied (the total is reported back).
// Safe to run again: existing rows (same id) are skipped.
export async function POST(request:Request){
 if(!requireAdmin(request))return NextResponse.json({error:"Please sign in."},{status:401});
 const b=await request.json().catch(()=>({}));
 const base=String(b.url||"https://formtraceker.vercel.app").replace(/\/+$/,"");
 try{
  const login=await fetch(base+"/api/admin/login",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({password:String(b.password||"")})});
  if(!login.ok)return NextResponse.json({error:"Old tracker login failed ("+login.status+")."},{status:400});
  const cookie=(login.headers.get("set-cookie")||"").split(";")[0];
  const get=async(path:string)=>{const r=await fetch(base+path,{headers:{cookie}});const j=await r.json();if(!r.ok)throw new Error(path+": "+(j.error||r.status));return j};
  const fj=await get("/api/admin/forms");const lj=await get("/api/admin/tracking-links");
  const lead=await get("/api/admin/leads?from="+encodeURIComponent("2000-01-01T00:00:00Z")+"&to="+encodeURIComponent(new Date(Date.now()+86400000).toISOString()));
  const forms:any[]=fj.forms||[],links:any[]=lj.links||[],leads:any[]=lead.leads||[];
  const slugToId=new Map(forms.map(f=>[f.slug,f.id]));
  const summary={forms:forms.length,links:links.length,leads:leads.length,oldTotalClicks:fj.stats?.clicks||0,oldConversions:fj.stats?.conversions||0};
  if(b.dryRun)return NextResponse.json({dryRun:true,...summary});
  const c=await db().connect();let added={forms:0,links:0,leads:0};
  try{
   await c.query("begin");
   for(const f of forms){const r=await c.query("insert into forms(id,slug,name,vendor_name,headline,target_url,logo_url,fields,created_at) values($1,$2,$3,$4,$5,$6,$7,$8,$9) on conflict do nothing",[f.id,f.slug,f.name,f.vendor_name||null,f.headline||"Get started today",f.target_url,f.logo_url||null,JSON.stringify(f.fields||[]),f.created_at]);added.forms+=r.rowCount||0}
   for(const l of links){const r=await c.query("insert into tracking_links(id,token,form_id,aff_id,sub_aff_id,created_at) values($1,$2,$3,$4,$5,$6) on conflict do nothing",[l.id,String(l.token).toLowerCase(),l.form_id,l.aff_id||"",l.sub_aff_id||"",l.created_at]);added.links+=r.rowCount||0}
   for(const x of leads){const fid=slugToId.get(x.forms?.slug);if(!fid)continue;const r=await c.query("insert into leads(id,form_id,name,phone,fields,attribution,status,created_at,imported) values($1,$2,$3,$4,$5,$6,$7,$8,true) on conflict do nothing",[x.id,fid,x.name,x.phone,x.fields||{},x.attribution||{},x.status||"pending",x.created_at]);added.leads+=r.rowCount||0}
   await c.query("commit");
  }catch(e){await c.query("rollback").catch(()=>{});throw e}finally{c.release()}
  return NextResponse.json({ok:true,...summary,added});
 }catch(e){return NextResponse.json({error:e instanceof Error?e.message:"Import failed."},{status:500})}
}
