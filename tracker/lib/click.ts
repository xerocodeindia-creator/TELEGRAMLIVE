import {NextResponse} from "next/server";
import {randomUUID} from "crypto";
import {one,q} from "@/lib/db";
// Short tracking link → records a click → sends the user to the hosted form (same as the old formtraceker /r/<token>).
export async function shortLink(request:Request,token:string){
 try{
  const link=await one<{id:string;form_id:string;aff_id:string;sub_aff_id:string;slug:string}>(
   "select l.id,l.form_id,l.aff_id,l.sub_aff_id,f.slug from tracking_links l join forms f on f.id=l.form_id where l.token=$1 and f.active",[String(token).toLowerCase()]);
  if(!link)return NextResponse.json({error:"Short tracking link not found."},{status:404});
  const clickId=randomUUID();const attribution:Record<string,string>={};if(link.aff_id)attribution.aff_id=link.aff_id;if(link.sub_aff_id)attribution.sub_aff_id=link.sub_aff_id;
  const tg=(new URL(request.url).searchParams.get("tg")||"").trim();if(/^[0-9]{3,20}$/.test(tg))attribution.tg=tg;
  await q("insert into clicks(form_id,link_id,click_id,attribution,user_agent,referer) values($1,$2,$3,$4,$5,$6)",[link.form_id,link.id,clickId,attribution,request.headers.get("user-agent"),request.headers.get("referer")]);
  const appBase=process.env.NEXT_PUBLIC_APP_URL||new URL(request.url).origin;
  const destination=new URL("/form/"+encodeURIComponent(link.slug),appBase);
  if(link.aff_id)destination.searchParams.set("aff_id",link.aff_id);if(link.sub_aff_id)destination.searchParams.set("sub_aff_id",link.sub_aff_id);destination.searchParams.set("click_id",clickId);if(attribution.tg)destination.searchParams.set("tg",attribution.tg);
  return NextResponse.redirect(destination,302);
 }catch(e){return NextResponse.json({error:e instanceof Error?e.message:"Tracking error."},{status:500})}
}
