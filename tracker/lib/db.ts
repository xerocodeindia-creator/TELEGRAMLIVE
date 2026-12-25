// TheTask tracker (6 Dec 2026): own PostgreSQL on the Hostinger VPS instead of Supabase.
import {Pool} from "pg";
import {createHmac,timingSafeEqual} from "node:crypto";

const g=globalThis as unknown as {__ttPool?:Pool};
export function db(){
 if(!g.__ttPool){
  if(!process.env.DATABASE_URL)throw new Error("Database is not configured on the server.");
  g.__ttPool=new Pool({connectionString:process.env.DATABASE_URL,max:10,idleTimeoutMillis:30000});
 }
 return g.__ttPool;
}
export async function q<T=any>(sql:string,params:unknown[]=[]):Promise<T[]>{const r=await db().query(sql,params);return r.rows as T[]}
export async function one<T=any>(sql:string,params:unknown[]=[]):Promise<T|null>{const r=await q<T>(sql,params);return r[0]??null}
export const isUnique=(e:unknown)=>String((e as {code?:string})?.code||"")==="23505";

// Short link endings that would clash with the site's own pages.
export const RESERVED=new Set(["api","form","go","r","terms","privacy","logos","_next","favicon.ico","robots.txt","admin","login","mcp","oauth",".well-known"]);

export function requireAdmin(request:Request){
 const secret=process.env.SESSION_SECRET;if(!secret)return false;
 const value=request.headers.get("cookie")?.split(";").map(v=>v.trim()).find(v=>v.startsWith("ft_admin="))?.slice("ft_admin=".length);
 if(!value)return false;const [timestamp,sig]=value.split(".");if(!timestamp||!sig||Date.now()-Number(timestamp)>7*24*60*60*1000||Number(timestamp)>Date.now())return false;
 const expected=createHmac("sha256",secret).update(timestamp).digest("hex");
 try{return timingSafeEqual(Buffer.from(sig,"hex"),Buffer.from(expected,"hex"));}catch{return false;}
}
