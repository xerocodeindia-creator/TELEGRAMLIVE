// Runs once when the dashboard server starts (Hostinger VPS, 6 Dec 2026).
// If the n8n webhook proxy secret is not set in the env, read it from the live Aarohi workflow's webhook path
// through the n8n API, so the secret never has to be copied by hand. Vercel (env already set) is unaffected.
export async function register() {
  if (process.env.NEXT_RUNTIME !== "nodejs") return;
  if (process.env.N8N_TELEGRAM_IMAGE_PROXY_SECRET) return;
  if ((process.env.NEXT_PUBLIC_BOT_NAME || "Aarohi").toLowerCase() === "aisha") return;
  const base = (process.env.N8N_BASE_URL || "").replace(/\/+$/, "");
  const key = process.env.N8N_API_KEY || "";
  if (!base || !key) return;
  const workflowId = process.env.N8N_MAIN_WORKFLOW_ID || "mBXoiYFVr4ntrUAG";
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
