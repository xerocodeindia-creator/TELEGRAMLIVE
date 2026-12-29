// Runs once when the dashboard server starts (Hostinger VPS, 6 Dec 2026).
// If the n8n webhook proxy secret is not set in the env, read it from the live bot workflow's webhook path
// through the n8n API, so the secret never has to be copied by hand. Vercel (env already set) is unaffected.
export async function register() {
  if (process.env.NEXT_RUNTIME !== "nodejs") return;
  // v8.0 (30 Dec 2026), Aarohi: the server reads the chats by itself right after a start, so the first person who opens the app does not wait for it.
  if ((process.env.NEXT_PUBLIC_BOT_NAME || "Aarohi").toLowerCase() !== "aisha" && process.env.N8N_API_KEY && !process.env.VERCEL)
    setTimeout(() => { fetch(`http://127.0.0.1:${process.env.PORT || 3000}/api/tq?warm=1`, { cache: "no-store" }).then(r => console.log("[startup] first read " + r.status)).catch(e => console.log("[startup] first read: " + (e instanceof Error ? e.message : e))); }, 4000);
  if (process.env.N8N_TELEGRAM_IMAGE_PROXY_SECRET) return;
  const base = (process.env.N8N_BASE_URL || "").replace(/\/+$/, "");
  const key = process.env.N8N_API_KEY || "";
  if (!base || !key) return;
  // Aarohi: mBXoiYFVr4ntrUAG, Aisha: BqozSd0qGo8zd3ke (6 Dec 2026). N8N_MAIN_WORKFLOW_ID wins if set.
  const isAisha = (process.env.NEXT_PUBLIC_BOT_NAME || "Aarohi").toLowerCase() === "aisha";
  const workflowId = process.env.N8N_MAIN_WORKFLOW_ID || (isAisha ? "BqozSd0qGo8zd3ke" : "mBXoiYFVr4ntrUAG");
  for (let attempt = 1; attempt <= 5; attempt++) {
    try {
      const r = await fetch(`${base}/api/v1/workflows/${workflowId}`, { headers: { "X-N8N-API-KEY": key }, cache: "no-store" });
      if (!r.ok) throw new Error(`n8n ${r.status}`);
      const wf = await r.json();
      for (const n of wf?.nodes || []) {
        const m = /^telegram-image-proxy-(.+)$/.exec(String(n?.parameters?.path || ""));
        if (m) { process.env.N8N_TELEGRAM_IMAGE_PROXY_SECRET = m[1]; console.log("[startup] n8n proxy secret loaded from workflow"); return; }
      }
      console.log("[startup] proxy webhook not found in workflow");
      return;
    } catch (e) {
      console.log(`[startup] proxy secret load attempt ${attempt} failed: ${e instanceof Error ? e.message : e}`);
      await new Promise(res => setTimeout(res, attempt * 2000));
    }
  }
}
