"use client";
import { useCallback, useEffect, useState } from "react";

// 8 Dec 2026: watch.thetask.tech — Aarohi Watchdog alerts (wrong / missing bot replies). Master login.
type Alert = { id: number; at: string; type: string; chatId: string; name: string; text: string };
type Data = { day: string; alerts: Alert[]; byType: Record<string, number>; runs: number; lastRun: { at: string; issues: number; checked: number } | null; checkedTotal: number };

const IST = 5.5 * 3600 * 1000;
const t = (s: string) => new Date(new Date(s).getTime() + IST).toISOString().slice(11, 16);
const ago = (s: string) => Math.max(0, Math.round((Date.now() - new Date(s).getTime()) / 60000));
const COLORS: Record<string, string> = {
  "Personal jawab": "#e11d48", "Galat fixed reply": "#ea580c", "Choice FinX galat": "#d97706", "Spam / repeat": "#7c3aed",
  "AI same jawab": "#2563eb", "Reply nahi gaya": "#0891b2", "Do it later galat": "#65a30d", "Approval ruk gaya?": "#dc2626",
};

export default function WatchPage() {
  const [day, setDay] = useState<"today" | "yesterday">("today");
  const [data, setData] = useState<Data | null>(null);
  const [err, setErr] = useState("");
  const [filter, setFilter] = useState("");
  const [other, setOther] = useState(false); // logged in, but not with the admin password
  const again = async () => { await fetch("/api/auth", { method: "DELETE" }).catch(() => undefined); location.replace("/login"); };

  const load = useCallback(async () => {
    try {
      const r = await fetch(`/api/watchdog?day=${day}`, { cache: "no-store" });
      if (r.status === 401) { location.href = "/login"; return; }
      setOther(r.status === 403); if (r.status === 403) { setErr(""); return; }
      const d = await r.json();
      if (!r.ok) throw new Error(d.error || "Load failed");
      setData(d); setErr("");
    } catch (e) { setErr(e instanceof Error ? e.message : "Load failed"); }
  }, [day]);

  useEffect(() => { load(); const id = setInterval(load, 60000); return () => clearInterval(id); }, [load]);

  const alerts = (data?.alerts || []).filter(a => !filter || a.type === filter);
  const runAge = data?.lastRun ? ago(data.lastRun.at) : null;
  const healthy = runAge !== null && runAge <= 15;

  return (
    <main style={{ minHeight: "100vh", background: "var(--bg, #f6f7fb)", color: "var(--text, #111827)", fontFamily: "system-ui, -apple-system, Segoe UI, sans-serif", padding: "18px 14px 40px" }}>
      <div style={{ maxWidth: 900, margin: "0 auto" }}>
        <header style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 10, flexWrap: "wrap" }}>
          <div>
            <div style={{ fontSize: 12, letterSpacing: 1, color: "#6b7280", fontWeight: 600 }}>XEROCODE BOT</div>
            <h1 style={{ margin: "2px 0 0", fontSize: 24 }}>🛡️ Watchdog</h1>
            <div style={{ fontSize: 13, color: "#6b7280" }}>Galat / missing reply alerts · har 10 min check · no AI cost</div>
          </div>
          <div style={{ display: "flex", gap: 6 }}>
            {(["today", "yesterday"] as const).map(d => (
              <button key={d} onClick={() => { setDay(d); setData(null); }} style={{ padding: "8px 14px", borderRadius: 10, border: "1px solid #d1d5db", background: day === d ? "#111827" : "#fff", color: day === d ? "#fff" : "#111827", fontWeight: 600, cursor: "pointer" }}>{d === "today" ? "Aaj" : "Kal"}</button>
            ))}
            <button onClick={load} style={{ color: "#111827", padding: "8px 12px", borderRadius: 10, border: "1px solid #d1d5db", background: "#fff", cursor: "pointer" }}>↻</button>
          </div>
        </header>

        <section style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(150px, 1fr))", gap: 10, marginTop: 16 }}>
          <Card label="Status" value={day === "today" ? (data?.lastRun ? (healthy ? "✅ Chal raha" : "⚠️ Ruka hua?") : "—") : "—"} sub={data?.lastRun ? `Last check ${t(data.lastRun.at)} (${runAge} min pehle)` : "Abhi koi check nahi"} />
          <Card label="Issues" value={String(data?.alerts.length ?? "—")} sub={day === "today" ? "aaj" : "kal"} strong={!!data?.alerts.length} />
          <Card label="Checks" value={String(data?.runs ?? "—")} sub={`${data?.checkedTotal ?? 0} messages dekhe`} />
        </section>

        {data && Object.keys(data.byType).length > 0 && (
          <div style={{ display: "flex", gap: 8, flexWrap: "wrap", marginTop: 14 }}>
            <Chip active={!filter} onClick={() => setFilter("")} color="#111827">Sab ({data.alerts.length})</Chip>
            {Object.entries(data.byType).sort((a, b) => b[1] - a[1]).map(([k, v]) => (
              <Chip key={k} active={filter === k} onClick={() => setFilter(filter === k ? "" : k)} color={COLORS[k] || "#374151"}>{k} ({v})</Chip>
            ))}
          </div>
        )}

        {err && <div style={{ marginTop: 14, padding: 12, borderRadius: 10, background: "#fef2f2", color: "#991b1b" }}>{err}</div>}
        {other && <div style={{ marginTop: 18, padding: 16, borderRadius: 12, background: "#fff", border: "1px solid #e5e7eb", color: "#111827", fontSize: 15, lineHeight: 1.5 }}>
          <b>Ye page sirf admin password se khulta hai.</b><div style={{ marginTop: 4 }}>Abhi aap website wale password se login ho. ASHISH TEAM app wala admin password dalo.</div>
          <button onClick={again} style={{ marginTop: 12, padding: "11px 16px", borderRadius: 10, border: 0, background: "#111827", color: "#fff", fontWeight: 700, fontSize: 15, cursor: "pointer" }}>Admin password se login karo</button>
        </div>}
        {!data && !err && !other && <div style={{ marginTop: 30, textAlign: "center", color: "#6b7280" }}>Load ho raha hai…</div>}
        {data && alerts.length === 0 && <div style={{ marginTop: 30, textAlign: "center", color: "#16a34a", fontWeight: 600 }}>✅ Koi galat reply nahi pakda gaya</div>}

        <section style={{ marginTop: 14, display: "flex", flexDirection: "column", gap: 10 }}>
          {alerts.map(a => (
            <article key={a.id} style={{ background: "#fff", color: "#111827", border: "1px solid #e5e7eb", borderLeft: `4px solid ${COLORS[a.type] || "#374151"}`, borderRadius: 12, padding: "12px 14px" }}>
              <div style={{ display: "flex", justifyContent: "space-between", gap: 8, alignItems: "center", flexWrap: "wrap" }}>
                <span style={{ fontSize: 12, fontWeight: 700, color: COLORS[a.type] || "#374151" }}>{a.type}</span>
                <span style={{ fontSize: 12, color: "#6b7280" }}>{t(a.at)} IST</span>
              </div>
              <div style={{ marginTop: 6, fontSize: 14, lineHeight: 1.45, whiteSpace: "pre-wrap", wordBreak: "break-word" }}>{a.text}</div>
              {a.chatId && /^\d+$/.test(a.chatId) && (
                <a href={`https://dash.thetask.tech/?chat=${a.chatId}`} target="_blank" rel="noreferrer" style={{ display: "inline-block", marginTop: 8, fontSize: 13, fontWeight: 600, color: "#2563eb", textDecoration: "none" }}>💬 Chat kholo ({a.name || a.chatId}) →</a>
              )}
            </article>
          ))}
        </section>
        <footer style={{ marginTop: 26, fontSize: 12, color: "#9ca3af", textAlign: "center" }}>Page har 1 minute mein khud refresh hota hai · Alerts admin Telegram par bhi jaate hain</footer>
      </div>
    </main>
  );
}

function Card({ label, value, sub, strong }: { label: string; value: string; sub: string; strong?: boolean }) {
  return (
    <div style={{ background: "#fff", border: "1px solid #e5e7eb", borderRadius: 12, padding: "12px 14px" }}>
      <div style={{ fontSize: 12, color: "#6b7280", fontWeight: 600 }}>{label}</div>
      <div style={{ fontSize: 22, fontWeight: 800, marginTop: 2, color: strong ? "#dc2626" : "#111827" }}>{value}</div>
      <div style={{ fontSize: 12, color: "#6b7280", marginTop: 2 }}>{sub}</div>
    </div>
  );
}
function Chip({ children, active, onClick, color }: { children: React.ReactNode; active: boolean; onClick: () => void; color: string }) {
  return <button onClick={onClick} style={{ padding: "6px 12px", borderRadius: 999, border: `1px solid ${color}`, background: active ? color : "#fff", color: active ? "#fff" : color, fontSize: 13, fontWeight: 600, cursor: "pointer" }}>{children}</button>;
}
