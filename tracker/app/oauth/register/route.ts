import {NextResponse} from "next/server";
import {goodCallback,newClient,ready} from "@/lib/mcp-auth";
export const runtime="nodejs";
export async function POST(request:Request){
 if(!ready())return NextResponse.json({error:"temporarily_unavailable"},{status:503});
 const b=await request.json().catch(()=>null);const uris=Array.isArray(b?.redirect_uris)?b.redirect_uris.map(String):[];
 if(!uris.length||!uris.every(goodCallback))return NextResponse.json({error:"invalid_redirect_uri",error_description:"Only Claude can connect to this server."},{status:400});
 return NextResponse.json({client_id:newClient(),client_id_issued_at:Math.floor(Date.now()/1000),client_name:String(b.client_name||"Claude").slice(0,80),redirect_uris:uris,grant_types:["authorization_code","refresh_token"],response_types:["code"],token_endpoint_auth_method:"none",scope:"tracker"},{status:201,headers:{"Cache-Control":"no-store"}});
}
