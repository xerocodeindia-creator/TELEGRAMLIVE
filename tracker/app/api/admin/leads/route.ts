import {NextResponse} from "next/server";
import {q,one,requireAdmin} from "@/lib/db";
export const runtime="nodejs";
export async function GET(request:Request){
 if(!requireAdmin(request))return NextResponse.json({error:"Please sign in to continue."},{status:401});
 try{
  const url=new URL(request.url);
  const from=url.searchParams.get("from");const to=url.searchParams.get("to");const trackingLinkId=url.searchParams.get("tracking_link_id");
  if(!from||!to||!Number.isFinite(Date.parse(from))||!Number.isFinite(Date.parse(to))||Date.parse(from)>=Date.parse(to))return NextResponse.json({error:"A valid date range is required."},{status:400});
  // 26 Dec 2026: ?limit=100 → only the newest ones plus the counts (the page stays light); without it everything (Excel).
  const limit=Math.min(2000,Math.max(0,Math.floor(Number(url.searchParams.get("limit"))||0)));
  let where="l.created_at>=$1 and l.created_at<$2";const args:unknown[]=[from,to];
  if(trackingLinkId){
   const link=await one<{id:string;form_id:string;sub_aff_id:string}>("select id,form_id,sub_aff_id from tracking_links where id=$1",[trackingLinkId]);
   if(!link)return NextResponse.json({error:"Tracking link not found."},{status:404});
   // Same rule as before: leads whose click came through this link (link_id, or the old sub_aff_id match).
   where+=" and l.attribution->>'click_id' in (select click_id from clicks c where c.form_id=$3 and (c.link_id=$4 or c.attribution->>'sub_aff_id'=$5))";args.push(link.form_id,link.id,link.sub_aff_id);
  }
  const [leads,n]=await Promise.all([
   q(`select l.id,l.name,l.phone,l.fields,l.attribution,l.status,l.created_at,json_build_object('name',f.name,'slug',f.slug,'fields',f.fields) as forms
    from leads l join forms f on f.id=l.form_id where ${where} order by l.created_at desc${limit?" limit "+limit:""}`,args),
   one<{total:number;people:number}>(`select count(*)::int total,count(distinct l.phone)::int people from leads l where ${where}`,args)]);
  return NextResponse.json({leads,total:n?.total||0,people:n?.people||0});
 }catch(e){return NextResponse.json({error:e instanceof Error?e.message:"Unable to load leads."},{status:500})}
}
