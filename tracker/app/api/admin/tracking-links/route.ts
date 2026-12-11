import {NextResponse} from "next/server";
import {randomBytes} from "crypto";
import {q,one,isUnique,requireAdmin,RESERVED} from "@/lib/db";
export const runtime="nodejs";
export async function GET(request:Request){
 if(!requireAdmin(request))return NextResponse.json({error:"Please sign in."},{status:401});
 try{const data=await q("select id,token,form_id,aff_id,sub_aff_id,created_at from tracking_links order by created_at desc");return NextResponse.json({links:data})}catch(e){return NextResponse.json({error:e instanceof Error?e.message:"Could not load tracking links."},{status:500})}
}
export async function POST(request:Request){
 if(!requireAdmin(request))return NextResponse.json({error:"Please sign in."},{status:401});
 try{
  const b=await request.json();const form_id=String(b.form_id||"");
  const aff_id=String(b.aff_id||"").trim();
  if(!form_id)return NextResponse.json({error:"Form is required."},{status:400});
  if(aff_id.length>100)return NextResponse.json({error:"Affiliate ID must be 100 characters or less."},{status:400});
  const form=await one<{id:string;slug:string}>("select id,slug from forms where id=$1 and active",[form_id]);
  if(!form)return NextResponse.json({error:"Form not found."},{status:404});
  for(let i=0;i<4;i++){
   const token=randomBytes(4).toString("base64url").replace(/[-_]/g,"").slice(0,6);
   const sub_aff_id="SUB"+randomBytes(4).toString("hex").slice(0,8).toUpperCase();
   try{await q("insert into tracking_links(token,form_id,aff_id,sub_aff_id) values($1,$2,$3,$4)",[token.toLowerCase(),form_id,aff_id,sub_aff_id]);return NextResponse.json({token:token.toLowerCase(),slug:form.slug,aff_id,sub_aff_id})}
   catch(err){if(!isUnique(err))throw err}
  }
  throw new Error("Could not create a unique short link. Try again.");
 }catch(e){return NextResponse.json({error:e instanceof Error?e.message:"Could not create short link."},{status:500})}
}
export async function DELETE(request:Request){
 if(!requireAdmin(request))return NextResponse.json({error:"Please sign in."},{status:401});
 try{
  const b=await request.json().catch(()=>({}));const id=String(b.id||"").trim();const token=String(b.token||"").trim();
  if(!id||!token)return NextResponse.json({error:"Link id and name are required."},{status:400});
  const link=await one<{id:string;token:string}>("select id,token from tracking_links where id=$1",[id]);
  if(!link)return NextResponse.json({error:"Link not found."},{status:404});
  if(link.token!==token)return NextResponse.json({error:"Link name does not match."},{status:400});
  await q("delete from tracking_links where id=$1",[id]);
  return NextResponse.json({ok:true,deleted:link.token});
 }catch(e){return NextResponse.json({error:e instanceof Error?e.message:"Could not delete link."},{status:500})}
}
// 12 Dec 2026: rename a short link ending (go.thetask.tech/<ending>). Old ending stops working; leads and clicks stay.
export async function PATCH(request:Request){
 if(!requireAdmin(request))return NextResponse.json({error:"Please sign in."},{status:401});
 try{
  const b=await request.json().catch(()=>({}));const id=String(b.id||"").trim();const token=String(b.token||"").trim().toLowerCase();
  if(!id||!token)return NextResponse.json({error:"Link id and new ending are required."},{status:400});
  if(token.length<3||token.length>60||!/^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(token))return NextResponse.json({error:"Link ending: 3-60 chhote letters, numbers aur hyphen (-) hi chalega."},{status:400});
  if(RESERVED.has(token))return NextResponse.json({error:"Ye ending reserved hai, koi aur naam chuno."},{status:409});
  const link=await one<{id:string;token:string}>("select id,token from tracking_links where id=$1",[id]);
  if(!link)return NextResponse.json({error:"Link not found."},{status:404});
  if(link.token===token)return NextResponse.json({ok:true,token,old:link.token});
  try{await q("update tracking_links set token=$1 where id=$2",[token,id])}
  catch(err){if(isUnique(err))return NextResponse.json({error:"Ye ending pehle se kisi aur link mein use ho rahi hai."},{status:409});throw err}
  return NextResponse.json({ok:true,token,old:link.token});
 }catch(e){return NextResponse.json({error:e instanceof Error?e.message:"Could not rename link."},{status:500})}
}
