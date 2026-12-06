import {shortLink} from "@/lib/click";
export const runtime="nodejs";
export async function GET(request:Request,{params}:{params:Promise<{token:string}>}){const {token}=await params;return shortLink(request,token)}
