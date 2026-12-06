import {NextResponse} from "next/server";
import {one} from "@/lib/db";
export const runtime="nodejs";
export async function GET(_request:Request,{params}:{params:Promise<{slug:string}>}){try{const {slug}=await params;const data=await one("select slug,name,headline,fields,logo_url from forms where slug=$1 and active",[slug]);if(!data)return NextResponse.json({error:"Form not found or inactive."},{status:404});return NextResponse.json({form:data})}catch(e){return NextResponse.json({error:e instanceof Error?e.message:"Unable to load form."},{status:500})}}
