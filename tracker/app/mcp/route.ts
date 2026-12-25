// Claude connector (MCP, Streamable HTTP, one JSON answer per request, no sessions kept).
import {NextResponse} from "next/server";
import {BASE,goodAccess} from "@/lib/mcp-auth";
import {INSTRUCTIONS,TOOLS,runTool} from "@/lib/mcp-tools";
export const runtime="nodejs";
export const dynamic="force-dynamic";
const VERSIONS=["2025-11-25","2025-06-18","2025-03-26"];
const denied=()=>NextResponse.json({error:"unauthorized"},{status:401,headers:{"WWW-Authenticate":`Bearer resource_metadata="${BASE}/.well-known/oauth-protected-resource/mcp", scope="tracker"`,"Cache-Control":"no-store"}});
type Rpc={jsonrpc?:string;id?:string|number|null;method?:string;params?:any};
async function answer(m:Rpc){
 if(!m||typeof m!=="object"||typeof m.method!=="string")return {jsonrpc:"2.0",id:null,error:{code:-32600,message:"Invalid request"}};
 if(m.id===undefined||m.id===null)return null; // notification
 const ok=(result:unknown)=>({jsonrpc:"2.0",id:m.id,result});
 switch(m.method){
  case "initialize":return ok({protocolVersion:VERSIONS.includes(m.params?.protocolVersion)?m.params.protocolVersion:VERSIONS[1],capabilities:{tools:{}},serverInfo:{name:"formtracker",title:"FormTracker",version:"1.0.0"},instructions:INSTRUCTIONS});
  case "ping":return ok({});
  case "tools/list":return ok({tools:TOOLS});
  case "tools/call":{
   const name=String(m.params?.name||"");
   if(!TOOLS.some(t=>t.name===name))return {jsonrpc:"2.0",id:m.id,error:{code:-32602,message:"Unknown tool: "+name.slice(0,60)}};
   try{const r=await runTool(name,m.params?.arguments||{});return ok({content:[{type:"text",text:JSON.stringify(r)}]})}
   catch(e){return ok({isError:true,content:[{type:"text",text:e instanceof Error?e.message:"Failed"}]})}
  }
  default:return {jsonrpc:"2.0",id:m.id,error:{code:-32601,message:"Method not found"}};
 }
}
export async function POST(request:Request){
 try{if(!(await goodAccess(request)))return denied()}catch{return NextResponse.json({error:"server_error"},{status:503})}
 const b=await request.json().catch(()=>undefined);
 if(b===undefined)return NextResponse.json({jsonrpc:"2.0",id:null,error:{code:-32700,message:"Parse error"}},{status:400});
 const many=Array.isArray(b),l=(await Promise.all((many?b.slice(0,20):[b]).map(answer))).filter(Boolean);
 if(!l.length)return new Response(null,{status:202});
 return NextResponse.json(many?l:l[0],{headers:{"Cache-Control":"no-store"}});
}
export async function GET(request:Request){if(!(await goodAccess(request).catch(()=>false)))return denied();return new Response(null,{status:405,headers:{Allow:"POST"}})}
