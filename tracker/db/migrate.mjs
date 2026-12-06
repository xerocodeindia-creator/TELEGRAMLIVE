// Applies db/schema.sql at container start (idempotent).
import pg from "pg";import fs from "node:fs";import path from "node:path";import {fileURLToPath} from "node:url";
const dir=path.dirname(fileURLToPath(import.meta.url));
const sql=fs.readFileSync(path.join(dir,"schema.sql"),"utf8");
for(let i=1;i<=30;i++){
 const c=new pg.Client({connectionString:process.env.DATABASE_URL});
 try{await c.connect();await c.query(sql);await c.end();console.log("[migrate] schema ok");process.exit(0)}
 catch(e){console.log(`[migrate] attempt ${i}: ${e.message}`);try{await c.end()}catch{};await new Promise(r=>setTimeout(r,2000))}
}
process.exit(1);
