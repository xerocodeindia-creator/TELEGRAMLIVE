import {NextResponse} from "next/server";
import {randomUUID} from "crypto";
import {one,q} from "@/lib/db";
export const runtime="nodejs";
export async function GET(request:Request,{params}:{params:Promise<{slug:string}>}){
 try{
  const {slug}=await params;const incoming=new URL(request.url);
  const form=await one<{id:string}>("select id from forms where slug=$1 and active",[slug]);
  if(!form)return NextResponse.json({error:"Tracking link not found."},{status:404});
  const clickId=randomUUID();const keys=["aff_id","sub_aff_id","utm_source","utm_medium","utm_campaign","utm_content","fbclid"];const attribution:Record<string,string>={};
  const shortAliases:Record<string,string>={a:"aff_id",s:"sub_aff_id"};
  for(const k of keys){const shortKey=Object.keys(shortAliases).find(alias=>shortAliases[alias]===k);const v=incoming.searchParams.get(k)||(shortKey?incoming.searchParams.get(shortKey):null);if(v)attribution[k]=v.slice(0,255)}
  const tg=(incoming.searchParams.get("tg")||"").trim();if(/^[0-9]{3,20}$/.test(tg))attribution.tg=tg;
  await q("insert into clicks(form_id,click_id,attribution,user_agent,referer) values($1,$2,$3,$4,$5)",[form.id,clickId,attribution,request.headers.get("user-agent"),request.headers.get("referer")]);
  const appBase=process.env.NEXT_PUBLIC_APP_URL||incoming.origin;const destination=new URL("/form/"+encodeURIComponent(slug),appBase);
  for(const [k,v] of Object.entries(attribution))destination.searchParams.set(k,v);
  destination.searchParams.set("click_id",clickId);
  return NextResponse.redirect(destination,302);
 }catch(e){return NextResponse.json({error:e instanceof Error?e.message:"Tracking error."},{status:500})}
}
