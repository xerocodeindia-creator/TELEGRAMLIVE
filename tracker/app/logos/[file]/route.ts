import {one} from "@/lib/db";
export const runtime="nodejs";
export async function GET(_r:Request,{params}:{params:Promise<{file:string}>}){
 const {file}=await params;
 const row=await one<{mime:string;data:Buffer}>("select mime,data from logos where id=$1",[file]).catch(()=>null);
 if(!row)return new Response("Not found",{status:404});
 // SVG is served as an image with a strict policy so it cannot run scripts.
 return new Response(new Uint8Array(row.data),{headers:{"Content-Type":row.mime,"Cache-Control":"public, max-age=31536000, immutable","Content-Security-Policy":"default-src 'none'; style-src 'unsafe-inline'","X-Content-Type-Options":"nosniff"}});
}
