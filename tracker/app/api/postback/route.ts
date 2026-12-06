import {NextResponse} from "next/server";
import {one} from "@/lib/db";
export const runtime="nodejs";
// GET /api/postback?key=SECRET&click_id=CLICK_ID&status=converted&transaction_id=ORDER123
export async function GET(request:Request){try{const u=new URL(request.url);const secret=process.env.POSTBACK_SECRET;if(!secret||u.searchParams.get("key")!==secret)return NextResponse.json({error:"Unauthorized postback."},{status:401});const clickId=u.searchParams.get("click_id"),status=u.searchParams.get("status")||"converted";if(!clickId||!["converted","rejected","pending"].includes(status))return NextResponse.json({error:"Valid click_id and status are required."},{status:400});
 const lead=await one<{id:string}>(`update leads set status=$1,conversion_ref=$2 where id=(select id from leads where attribution->>'click_id'=$3 order by created_at desc limit 1) returning id`,[status,u.searchParams.get("transaction_id"),clickId]);
 if(!lead)return NextResponse.json({error:"No lead found for this click_id."},{status:404});return NextResponse.json({success:true,lead_id:lead.id,status})}catch(e){return NextResponse.json({error:e instanceof Error?e.message:"Postback failed."},{status:500})}}
