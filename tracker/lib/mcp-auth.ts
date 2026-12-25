// 26 Dec 2026: sign-in for the Claude connector (OAuth 2.1: public client, PKCE S256, rotating refresh tokens).
// The person signs in with the tracker password; only Claude's own callback address is accepted.
import {createHash,createHmac,randomBytes,timingSafeEqual} from "node:crypto";
import {one,q} from "@/lib/db";
export const BASE=(process.env["NEXT_PUBLIC_APP_URL"]||"https://go.thetask.tech").replace(/\/+$/,"");
export const RESOURCE=BASE+"/mcp";
const CALLBACKS=new Set(["https://claude.ai/api/mcp/auth_callback","https://claude.com/api/mcp/auth_callback"]);
export const goodCallback=(u:string)=>CALLBACKS.has(u);
export const sha=(s:string)=>createHash("sha256").update(s).digest("hex");
const sign=(s:string)=>createHmac("sha256",process.env.SESSION_SECRET||"").update("mcp:"+s).digest("base64url");
const same=(a:string,b:string)=>{const x=Buffer.from(a),y=Buffer.from(b);return x.length===y.length&&timingSafeEqual(x,y)};
export const ready=()=>!!process.env.SESSION_SECRET&&!!process.env.ADMIN_PASSWORD;
export const signed=sign;
export function newClient(){const id="claude-"+randomBytes(9).toString("base64url");return id+"."+sign(id).slice(0,24)}
export function goodClient(v:string){const i=v.lastIndexOf(".");return i>0&&same(v.slice(i+1),sign(v.slice(0,i)).slice(0,24))}
export const goodPassword=(p:string)=>!!process.env.ADMIN_PASSWORD&&same(sha(p),sha(process.env.ADMIN_PASSWORD));

// Wrong passwords: 5 per address and 40 in all within 10 minutes, then wait.
const g=globalThis as unknown as {__mcpBad?:Map<string,number[]>};
const bad=():Map<string,number[]>=>(g.__mcpBad??=new Map());
const recent=(k:string)=>{const l=(bad().get(k)||[]).filter(t=>Date.now()-t<600000);if(l.length)bad().set(k,l);else bad().delete(k);return l};
export const blocked=(ip:string)=>recent(ip).length>=5||recent("*").length>=40;
export function wrong(ip:string){for(const k of [ip,"*"])bad().set(k,[...recent(k),Date.now()])}
export const addressOf=(r:Request)=>(r.headers.get("x-forwarded-for")||"").split(",").pop()!.trim()||"?";

export async function newCode(client:string,redirect:string,challenge:string){
 const code=randomBytes(32).toString("base64url");
 await q("delete from mcp_codes where expires_at<now()-interval '1 day'");
 await q("insert into mcp_codes(code_hash,client_id,redirect_uri,challenge,expires_at) values($1,$2,$3,$4,now()+interval '5 minutes')",[sha(code),client,redirect,challenge]);
 return code;
}
const pair=()=>({access:"tta_"+randomBytes(32).toString("base64url"),refresh:"ttr_"+randomBytes(32).toString("base64url")});
export type Tokens={access:string;refresh:string};
export async function useCode(code:string,client:string,redirect:string,verifier:string):Promise<Tokens|null>{
 const c=await one<{client_id:string;redirect_uri:string;challenge:string}>("update mcp_codes set used=true where code_hash=$1 and not used and expires_at>now() returning client_id,redirect_uri,challenge",[sha(code)]);
 if(!c||c.client_id!==client||c.redirect_uri!==redirect||!/^[\w.~-]{43,128}$/.test(verifier)||!same(createHash("sha256").update(verifier).digest("base64url"),c.challenge))return null;
 const t=pair();
 await q("insert into mcp_sessions(access_hash,access_expires,refresh_hash) values($1,now()+interval '1 hour',$2)",[sha(t.access),sha(t.refresh)]);
 return t;
}
export async function useRefresh(refresh:string):Promise<Tokens|null>{
 const h=sha(refresh),t=pair();
 // The token just replaced still works for a minute, in case Claude did not get our answer.
 const s=await one("update mcp_sessions set old_refresh_hash=$1,refresh_hash=$2,access_hash=$3,access_expires=now()+interval '1 hour',refreshed_at=now() where (refresh_hash=$1 or (old_refresh_hash=$1 and refreshed_at>now()-interval '1 minute')) and refreshed_at>now()-interval '90 days' returning id",[h,sha(t.refresh),sha(t.access)]);
 if(s)return t;
 await q("delete from mcp_sessions where old_refresh_hash=$1",[h]); // an old token used again later: somebody else may have it
 return null;
}
export async function goodAccess(request:Request){
 const m=/^Bearer\s+(tta_[\w-]+)$/i.exec(request.headers.get("authorization")||"");if(!m)return false;
 return !!(await one("update mcp_sessions set last_used_at=now() where access_hash=$1 and access_expires>now() returning id",[sha(m[1])]));
}
