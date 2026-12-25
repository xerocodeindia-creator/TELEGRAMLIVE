import {NextResponse} from "next/server";
import {BASE,RESOURCE} from "@/lib/mcp-auth";
export const dynamic="force-dynamic";
export async function GET(){return NextResponse.json({resource:RESOURCE,authorization_servers:[BASE],scopes_supported:["tracker"],bearer_methods_supported:["header"],resource_name:"FormTracker"})}
