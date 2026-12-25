import {NextResponse} from "next/server";
import {goodClient,ready,useCode,useRefresh} from "@/lib/mcp-auth";
export const runtime="nodejs";
const out=(b:unknown,status=200)=>NextResponse.json(b,{status,headers:{"Cache-Control":"no-store","Pragma":"no-cache"}});
export async function POST(request:Request){
 if(!ready())return out({error:"temporarily_unavailable"},503);
 try{
  const f=new URLSearchParams(await request.text()),v=(k:string)=>f.get(k)||"";
  const kind=v("grant_type");
  if(kind!=="authorization_code"&&kind!=="refresh_token")return out({error:"unsupported_grant_type"},400);
  if(!goodClient(v("client_id")))return out({error:"invalid_client"},401);
  const t=kind==="refresh_token"?await useRefresh(v("refresh_token")):await useCode(v("code"),v("client_id"),v("redirect_uri"),v("code_verifier"));
  return t?out({access_token:t.access,token_type:"Bearer",expires_in:3600,refresh_token:t.refresh,scope:"tracker"}):out({error:"invalid_grant"},400);
 }catch(e){console.log("[oauth/token] "+(e instanceof Error?e.message:e));return out({error:"server_error"},500)}
}
