import {NextResponse} from "next/server";
import {BASE} from "@/lib/mcp-auth";
export const dynamic="force-dynamic";
export async function GET(){return NextResponse.json({issuer:BASE,authorization_endpoint:BASE+"/oauth/authorize",token_endpoint:BASE+"/oauth/token",registration_endpoint:BASE+"/oauth/register",response_types_supported:["code"],grant_types_supported:["authorization_code","refresh_token"],code_challenge_methods_supported:["S256"],token_endpoint_auth_methods_supported:["none"],scopes_supported:["tracker"]})}
