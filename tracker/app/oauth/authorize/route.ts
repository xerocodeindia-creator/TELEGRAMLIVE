import {NextResponse} from "next/server";
import {RESOURCE,addressOf,blocked,goodCallback,goodClient,goodPassword,newCode,ready,wrong} from "@/lib/mcp-auth";
export const runtime="nodejs";
const KEYS=["client_id","redirect_uri","response_type","code_challenge","code_challenge_method","state","scope","resource"];
const esc=(s:string)=>s.replace(/[&<>"']/g,c=>"&#"+c.charCodeAt(0)+";");
function page(body:string,status=200){return new Response(`<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex"><title>Connect Claude · FormTracker</title><style>
body{margin:0;min-height:100vh;display:grid;place-items:center;background:#07070d;color:#f5f4fb;font:16px/1.5 system-ui,sans-serif;padding:20px;box-sizing:border-box}
main{width:100%;max-width:400px;background:#12121b;border:1px solid #2a2a3a;border-radius:22px;padding:28px;box-sizing:border-box}
h1{font-size:23px;margin:0 0 6px}p{color:#a9a9ba;margin:0 0 14px;font-size:15px}ul{margin:0 0 20px;padding-left:20px;color:#d6d5e2;font-size:15px}
label{display:block;font-size:13px;font-weight:600;color:#b5b3c2;margin-bottom:6px}input{width:100%;box-sizing:border-box;padding:14px;border-radius:12px;border:1px solid #34344a;background:#07070d;color:#fff;font-size:16px}
button{width:100%;margin-top:14px;padding:14px;border:0;border-radius:13px;background:#7654f6;color:#fff;font-size:16px;font-weight:700}.e{color:#ff9d9d;margin:12px 0 0}</style></head><body><main>${body}</main></body></html>`,{status,headers:{"Content-Type":"text/html; charset=utf-8","Cache-Control":"no-store","X-Frame-Options":"DENY","Content-Security-Policy":"default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'","Referrer-Policy":"no-referrer"}})}
function problem(p:URLSearchParams){
 const v=(k:string)=>p.get(k)||"";
 if(!ready())return "The tracker login is not set up on the server.";
 if(!goodClient(v("client_id"))||!goodCallback(v("redirect_uri")))return "This request does not come from Claude.";
 if(v("response_type")!=="code"||v("code_challenge_method")!=="S256"||!/^[\w-]{43}$/.test(v("code_challenge")))return "The sign-in request is not complete. Start again in Claude.";
 if(v("resource")&&v("resource").replace(/\/+$/,"")!==RESOURCE)return "This request is for another server.";
 return "";
}
const form=(p:URLSearchParams,error="")=>`<h1>Connect Claude</h1><p>Claude (${esc(new URL(p.get("redirect_uri")!).hostname)}) wants to use your FormTracker. It can:</p><ul><li>See campaigns, leads and link history</li><li>Change links and create campaigns, after showing you first</li><li>Not delete anything</li></ul><form method="post" action="/oauth/authorize">${KEYS.map(k=>`<input type="hidden" name="${k}" value="${esc(p.get(k)||"")}">`).join("")}<label for="pw">Tracker password</label><input id="pw" name="password" type="password" autocomplete="current-password" required autofocus><button>Connect</button>${error?`<p class="e">${esc(error)}</p>`:""}</form>`;
export async function GET(request:Request){const p=new URL(request.url).searchParams,x=problem(p);return x?page(`<h1>Cannot connect</h1><p>${esc(x)}</p>`,400):page(form(p))}
export async function POST(request:Request){
 const p=new URLSearchParams(await request.text()),x=problem(p),ip=addressOf(request);
 if(x)return page(`<h1>Cannot connect</h1><p>${esc(x)}</p>`,400);
 if(blocked(ip))return page(form(p,"Too many wrong tries. Wait 10 minutes."),429);
 if(!goodPassword(p.get("password")||"")){wrong(ip);return page(form(p,"Incorrect password."),401)}
 const u=new URL(p.get("redirect_uri")!);u.searchParams.set("code",await newCode(p.get("client_id")!,p.get("redirect_uri")!,p.get("code_challenge")!));if(p.get("state"))u.searchParams.set("state",p.get("state")!);
 return NextResponse.redirect(u,{status:303,headers:{"Cache-Control":"no-store"}});
}
