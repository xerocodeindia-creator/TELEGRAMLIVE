import {NextResponse} from "next/server";
import {randomUUID} from "crypto";
import {q,requireAdmin} from "@/lib/db";
export const runtime="nodejs";
// Logos are kept in our own database and served from /logos/<id>.
export async function POST(request:Request){
 if(!requireAdmin(request))return NextResponse.json({error:"Please sign in."},{status:401});
 try{
  const body=await request.json();const fileName=String(body.file_name||"logo.png");
  const mime=String(body.mime_type||"");const raw=String(body.data||"");
  if(!["image/png","image/jpeg","image/webp","image/svg+xml"].includes(mime))return NextResponse.json({error:"Upload PNG, JPG, WEBP or SVG image."},{status:400});
  const buffer=Buffer.from(raw.replace(/^data:[^,]+,/,""),"base64");
  if(!buffer.length||buffer.length>2*1024*1024)return NextResponse.json({error:"Logo must be smaller than 2 MB."},{status:400});
  const ext=(fileName.split(".").pop()?.toLowerCase()||"png").replace(/[^a-z0-9]/g,"").slice(0,5)||"png";const id=randomUUID()+"."+ext;
  await q("insert into logos(id,mime,data) values($1,$2,$3)",[id,mime,buffer]);
  const base=process.env.NEXT_PUBLIC_APP_URL||new URL(request.url).origin;
  return NextResponse.json({logo_url:base+"/logos/"+id});
 }catch(e){return NextResponse.json({error:e instanceof Error?e.message:"Logo upload failed."},{status:500})}
}
