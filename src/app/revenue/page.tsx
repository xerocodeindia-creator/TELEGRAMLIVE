"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { Bot, MessageCircle, IndianRupee, RefreshCw, Settings2, Pencil, X, ArrowUpRight, CalendarDays, RotateCcw } from "lucide-react";
import s from "./revenue.module.css";

// Revenue tab (19 Dec 2026, Aarohi only; English UI). Accounts come live from the bot; rates and per-day corrections are editable.
type AppRate = { app: string; report: number; trade: number; tradeRs: number; nonTradeRs: number };
type Fix = { opened?: number; reported?: number; traded?: number };
type DayFix = Record<string, Fix>;
type Data = { range: { from: string; to: string; label: string }; counts: Record<string, Record<string, number>>; rates: AppRate[]; fixes: Record<string, DayFix> };
type Calc = { opened: number; reported: number; traded: number; rs: number; edited: boolean };

const COLORS: Record<string, string> = { "Angel One": "#1f8f5a", "Choice FinX": "#3b6fd8", "Upstox": "#5a3fd6", "Stocko": "#e0892b", "HDFC SKY": "#8a4bd0", "5paisa": "#d04b6f", "Bajaj": "#5f6b7a" };
const color = (app: string) => COLORS[app] || "#5f6b7a";
const inr = (n: number) => "₹" + Math.round(n).toLocaleString("en-IN");
const n1 = (n: number) => Math.round(n).toLocaleString("en-IN");
const IST = 5.5 * 3600 * 1000;
const istToday = () => new Date(Date.now() + IST).toISOString().slice(0, 10);
const addDays = (d: string, k: number) => new Date(Date.parse(d + "T00:00:00Z") + k * 86400000).toISOString().slice(0, 10);
const dayLabel = (d: string) => new Date(d + "T00:00:00Z").toLocaleDateString("en-IN", { day: "numeric", month: "short", timeZone: "UTC" });
const weekday = (d: string) => new Date(d + "T00:00:00Z").toLocaleDateString("en-IN", { weekday: "short", timeZone: "UTC" });

function calc(opened: number, r: AppRate | undefined, f: Fix | undefined): Calc {
  const o = f?.opened ?? opened;
  const rep = f?.reported ?? o * (r?.report || 0) / 100;
  const tr = Math.min(rep, f?.traded ?? rep * (r?.trade || 0) / 100);
  const rs = tr * (r?.tradeRs || 0) + (rep - tr) * (r?.nonTradeRs || 0);
  return { opened: o, reported: rep, traded: tr, rs, edited: !!f && Object.keys(f).length > 0 };
}
const perHundred = (r: AppRate) => calc(100, r, undefined).rs;

const RANGES: [string, string][] = [["today", "Today"], ["yesterday", "Yesterday"], ["7d", "Last 7 days"], ["month", "This month"], ["lastmonth", "Last month"], ["custom", "Custom"]];

export default function RevenuePage() {
  const [range, setRange] = useState("today");
  const [from, setFrom] = useState(addDays(istToday(), -6));
  const [to, setTo] = useState(istToday());
  const [data, setData] = useState<Data | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [ratesOpen, setRatesOpen] = useState(false);
  const [editDay, setEditDay] = useState("");
  const [toast, setToast] = useState("");

  const query = useMemo(() => {
    if (range === "lastmonth") {
      const first = istToday().slice(0, 8) + "01", end = addDays(first, -1);
      return `range=custom&from=${end.slice(0, 8)}01&to=${end}`;
    }
    if (range === "custom") return `range=custom&from=${from}&to=${to}`;
    return `range=${range}`;
  }, [range, from, to]);

  const load = useCallback(async (fresh = false) => {
    setLoading(true);
    try {
      const res = await fetch(`/api/revenue?${query}${fresh ? "&fresh=1" : ""}`, { cache: "no-store" });
      if (res.status === 401) { location.replace("/login"); return; }
      const j = await res.json();
      if (!res.ok) throw new Error(j.error || "Load failed");
      setData(j); setError("");
    } catch (e) { setError(e instanceof Error ? e.message : "Network error"); }
    finally { setLoading(false); }
  }, [query]);

  useEffect(() => { load(); const t = window.setInterval(() => { if (!document.hidden) load(); }, 60000); return () => window.clearInterval(t); }, [load]);

  const flash = (t: string) => { setToast(t); window.setTimeout(() => setToast(x => (x === t ? "" : x)), 3000); };

  // Every day of the range, with numbers per app.
  const view = useMemo(() => {
    if (!data) return null;
    const rateOf = new Map(data.rates.map(r => [r.app, r]));
    const days: string[] = [];
    for (let d = data.range.from; d <= data.range.to && days.length < 400; d = addDays(d, 1)) days.push(d);
    const seen = new Set<string>();
    for (const d of days) { for (const a of Object.keys(data.counts[d] || {})) seen.add(a); for (const a of Object.keys(data.fixes[d] || {})) seen.add(a); }
    const apps = data.rates.map(r => r.app).filter(a => seen.has(a) || (rateOf.get(a)!.report > 0 && ["Angel One", "Choice FinX", "Upstox", "Stocko", "HDFC SKY"].includes(a)));
    for (const a of seen) if (!apps.includes(a)) apps.push(a);
    const rows = days.map(d => {
      const per: Record<string, Calc> = {};
      let total = 0, opened = 0, edited = false;
      for (const a of apps) { const c = calc(data.counts[d]?.[a] || 0, rateOf.get(a), data.fixes[d]?.[a]); per[a] = c; total += c.rs; opened += c.opened; edited ||= c.edited; }
      return { day: d, per, total, opened, edited };
    }).reverse();
    const byApp = apps.map(a => {
      const sum = rows.reduce((acc, r) => ({ opened: acc.opened + r.per[a].opened, reported: acc.reported + r.per[a].reported, traded: acc.traded + r.per[a].traded, rs: acc.rs + r.per[a].rs }), { opened: 0, reported: 0, traded: 0, rs: 0 });
      return { app: a, ...sum, rate: rateOf.get(a) };
    });
    const total = byApp.reduce((x, a) => x + a.rs, 0);
    const opened = byApp.reduce((x, a) => x + a.opened, 0);
    const reported = byApp.reduce((x, a) => x + a.reported, 0);
    const traded = byApp.reduce((x, a) => x + a.traded, 0);
    return { apps, rows, byApp, total, opened, reported, traded, rateOf };
  }, [data]);

  async function save(body: object, ok: string) {
    const res = await fetch("/api/revenue", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body) });
    const j = await res.json().catch(() => ({}));
    if (!res.ok) { flash(j.error || "Could not save"); return false; }
    flash(ok); await load(); return true;
  }

  const label = range === "lastmonth" ? "Last month" : range === "custom" ? `${dayLabel(from)} – ${dayLabel(to)}` : RANGES.find(r => r[0] === range)?.[1] || "";

  return (
    <main className={s.page}>
      <header className={s.top}>
        <div className={s.brand}><span className={s.logo}><Bot size={18} /></span><b>XeroCode</b></div>
        <nav className={s.nav}>
          <Link href="/" className={s.navItem}><MessageCircle size={15} />Chats</Link>
          <span className={s.navActive}><IndianRupee size={15} />Revenue</span>
        </nav>
        <div className={s.topRight}>
          <button className={s.round} onClick={() => load(true)} title="Refresh" aria-label="Refresh"><RefreshCw size={17} className={loading ? s.spin : ""} /></button>
          <button className={s.round} onClick={() => setRatesOpen(true)} title="Edit rates" aria-label="Rates"><Settings2 size={17} /></button>
        </div>
      </header>

      <section className={s.head}>
        <h1>Expected Revenue, <span>{label}</span></h1>
        <div className={s.ranges}>
          {RANGES.map(([k, t]) => <button key={k} className={range === k ? s.pillOn : s.pill} onClick={() => setRange(k)}>{t}</button>)}
          {range === "custom" && (
            <span className={s.custom}><CalendarDays size={15} />
              <input type="date" value={from} max={to} onChange={e => setFrom(e.target.value)} />
              <span>–</span>
              <input type="date" value={to} min={from} max={istToday()} onChange={e => setTo(e.target.value)} />
            </span>
          )}
        </div>
      </section>

      {error && <div className={s.error}>{error} <button onClick={() => load(true)}>Retry</button></div>}

      {!view ? <div className={s.loading}>Loading…</div> : (
        <>
          <section className={s.grid}>
            <div className={s.card}>
              <div className={s.cardHead}><div><h3>Total Expected Profit</h3><small>{data!.range.from === data!.range.to ? dayLabel(data!.range.from) : `${dayLabel(data!.range.from)} – ${dayLabel(data!.range.to)}`}</small></div><button className={s.round} onClick={() => setRatesOpen(true)} aria-label="Rates"><ArrowUpRight size={16} /></button></div>
              <div className={s.hero}>
                <small>Expected Revenue</small>
                <strong>{inr(view.total)}</strong>
                <div className={s.heroRow}><span>{view.opened} accounts opened</span><span>{n1(view.reported)} reported</span></div>
              </div>
              <div className={s.mini}>
                <div><small>Per account average</small><b>{view.opened ? inr(view.total / view.opened) : "₹0"}</b></div>
                <span className={s.badge}>{n1(view.traded)} trading</span>
              </div>
            </div>

            <div className={`${s.card} ${s.chartCard}`}>
              <div className={s.cardHead}><div><h3>{view.rows.length > 1 ? "Daily Revenue" : "Revenue by App"}</h3><small>{view.rows.length > 1 ? "Expected profit per day" : "Expected profit per app"}</small></div></div>
              <Chart view={view} />
            </div>

            <div className={s.card}>
              <div className={s.cardHead}><div><h3>Funnel</h3><small>Opened → Reported → Traded</small></div></div>
              <div className={s.funnel}>
                {[["Accounts opened", view.opened], ["In partner report", view.reported], ["Expected to trade", view.traded]].map(([t, v], i) => (
                  <div key={String(t)} className={s.fRow}>
                    <div className={s.fTop}><span>{t}</span><b>{n1(Number(v))}</b></div>
                    <div className={s.fBar}><i style={{ width: `${view.opened ? Math.max(3, Number(v) / view.opened * 100) : 0}%`, opacity: 1 - i * 0.25 }} /></div>
                  </div>
                ))}
              </div>
              <div className={s.note}>If a number looks wrong, fix that day with ✏️ in the table below.</div>
            </div>
          </section>

          <section className={s.apps}>
            {view.byApp.map(a => (
              <div key={a.app} className={s.appCard}>
                <div className={s.appTop}><span className={s.dot} style={{ background: color(a.app) }} /><b>{a.app}</b><span className={s.appRs}>{inr(a.rs)}</span></div>
                <div className={s.appNums}>
                  <div><small>Opened</small><b>{n1(a.opened)}</b></div>
                  <div><small>Reported</small><b>{n1(a.reported)}</b></div>
                  <div><small>Traded</small><b>{n1(a.traded)}</b></div>
                </div>
                <div className={s.share}><i style={{ width: `${view.total ? a.rs / view.total * 100 : 0}%`, background: color(a.app) }} /></div>
                <small className={s.rateLine}>{a.rate ? `${a.rate.report}% report · ${a.rate.trade}% trade · ₹${a.rate.tradeRs}/${a.rate.nonTradeRs}` : "No rate set"}</small>
              </div>
            ))}
          </section>

          <section className={`${s.card} ${s.tableCard}`}>
            <div className={s.cardHead}><div><h3>Day-wise Breakdown</h3><small>Accounts approved by the bot · ✏️ = correct a wrong number</small></div></div>
            <div className={s.tableWrap}>
              <table className={s.table}>
                <thead><tr><th>Date</th>{view.apps.map(a => <th key={a}>{a}</th>)}<th>Total accounts</th><th>Expected ₹</th><th /></tr></thead>
                <tbody>
                  {view.rows.map(r => (
                    <tr key={r.day}>
                      <td><b>{dayLabel(r.day)}</b><small> {weekday(r.day)}</small>{r.edited && <span className={s.editedTag}>edited</span>}</td>
                      {view.apps.map(a => <td key={a} className={r.per[a].edited ? s.cellEdited : ""}>{n1(r.per[a].opened)}</td>)}
                      <td>{n1(r.opened)}</td>
                      <td className={s.rsCell}>{inr(r.total)}</td>
                      <td><button className={s.editBtn} onClick={() => setEditDay(r.day)} aria-label={`Edit ${r.day}`}><Pencil size={14} /></button></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>
        </>
      )}

      {ratesOpen && data && <RatesModal rates={data.rates} onClose={() => setRatesOpen(false)} onSave={async r => { if (await save({ type: "rates", rates: r }, "Rates saved ✅")) setRatesOpen(false); }} />}
      {editDay && data && view && <DayModal day={editDay} apps={view.apps} counts={data.counts[editDay] || {}} fix={data.fixes[editDay] || {}} rateOf={view.rateOf} onClose={() => setEditDay("")} onSave={async f => { if (await save({ type: "day", day: editDay, fix: f }, `${dayLabel(editDay)} saved ✅`)) setEditDay(""); }} />}
      {toast && <div className={s.toast}>{toast}</div>}
    </main>
  );
}

function Chart({ view }: { view: NonNullable<ReturnType<typeof useViewType>> }) {
  const bars = view.rows.length > 1
    ? [...view.rows].reverse().map(r => ({ k: r.day, label: view.rows.length > 10 ? dayLabel(r.day).split(" ")[0] : dayLabel(r.day), v: r.total, c: "" }))
    : view.byApp.map(a => ({ k: a.app, label: a.app.split(" ")[0], v: a.rs, c: color(a.app) }));
  const max = Math.max(1, ...bars.map(b => b.v));
  const top = bars.reduce((m, b, i) => (b.v > bars[m].v ? i : m), 0);
  return (
    <div className={s.chart} style={{ gap: bars.length > 12 ? 4 : undefined }}>
      {bars.map((b, i) => (
        <div key={b.k} className={s.barCol} title={`${b.label}: ${inr(b.v)}`}>
          {i === top && b.v > 0 && <span className={s.barTip} style={i > bars.length - 3 && bars.length > 4 ? { right: 0 } : i < 2 && bars.length > 4 ? { left: 0 } : {}}>{inr(b.v)}</span>}
          <div className={i === top ? s.barTop : s.bar} style={{ height: `${Math.max(4, b.v / max * 100)}%`, ...(b.c ? { backgroundColor: i === top ? b.c : b.c + "99" } : {}) }} />
          <small>{b.label}</small>
        </div>
      ))}
    </div>
  );
}
// Type helper for Chart props (the shape returned by the view memo).
function useViewType() { return null as null | { rows: { day: string; total: number }[]; byApp: { app: string; rs: number }[] }; }

function RatesModal({ rates, onClose, onSave }: { rates: AppRate[]; onClose: () => void; onSave: (r: AppRate[]) => void }) {
  const [list, setList] = useState<AppRate[]>(rates.map(r => ({ ...r })));
  const [busy, setBusy] = useState(false);
  const [newApp, setNewApp] = useState("");
  const set = (i: number, k: keyof AppRate, v: string) => setList(l => l.map((r, j) => (j === i ? { ...r, [k]: k === "app" ? v : Number(v) || 0 } : r)));
  return (
    <div className={s.overlay} onClick={onClose}>
      <div className={s.modal} onClick={e => e.stopPropagation()}>
        <div className={s.modalHead}><h3>Edit rates</h3><button className={s.round} onClick={onClose} aria-label="Close"><X size={16} /></button></div>
        <p className={s.help}>Report % = share of opened accounts that appear in the partner report. Trade % = share of reported accounts that trade.</p>
        <div className={s.rateList}>
          {list.map((r, i) => (
            <div key={i} className={s.rateCard}>
              <div className={s.rateTitle}><span className={s.dot} style={{ background: color(r.app) }} /><b>{r.app}</b><span className={s.example}>100 opened = {inr(perHundred(r))}</span></div>
              <div className={s.fields}>
                <label>Report %<input type="number" min={0} max={100} value={r.report} onChange={e => set(i, "report", e.target.value)} /></label>
                <label>Trade %<input type="number" min={0} max={100} value={r.trade} onChange={e => set(i, "trade", e.target.value)} /></label>
                <label>₹ / trade account<input type="number" min={0} value={r.tradeRs} onChange={e => set(i, "tradeRs", e.target.value)} /></label>
                <label>₹ / non-trade<input type="number" min={0} value={r.nonTradeRs} onChange={e => set(i, "nonTradeRs", e.target.value)} /></label>
              </div>
            </div>
          ))}
        </div>
        <div className={s.addRow}>
          <input placeholder="New app name (e.g. Upstox)" value={newApp} onChange={e => setNewApp(e.target.value)} />
          <button className={s.pill} onClick={() => { const a = newApp.trim(); if (a && !list.some(x => x.app.toLowerCase() === a.toLowerCase())) { setList(l => [...l, { app: a, report: 0, trade: 0, tradeRs: 0, nonTradeRs: 0 }]); setNewApp(""); } }}>+ Add</button>
        </div>
        <div className={s.modalFoot}><button className={s.ghost} onClick={onClose}>Cancel</button><button className={s.primary} disabled={busy} onClick={async () => { setBusy(true); await onSave(list); setBusy(false); }}>{busy ? "Saving…" : "Save rates"}</button></div>
      </div>
    </div>
  );
}

function DayModal({ day, apps, counts, fix, rateOf, onClose, onSave }: { day: string; apps: string[]; counts: Record<string, number>; fix: DayFix; rateOf: Map<string, AppRate>; onClose: () => void; onSave: (f: DayFix) => void }) {
  const [f, setF] = useState<Record<string, Record<string, string>>>(() => Object.fromEntries(apps.map(a => [a, Object.fromEntries(["opened", "reported", "traded"].map(k => [k, fix[a]?.[k as keyof Fix] !== undefined ? String(fix[a][k as keyof Fix]) : ""]))])));
  const [busy, setBusy] = useState(false);
  const set = (a: string, k: string, v: string) => setF(x => ({ ...x, [a]: { ...x[a], [k]: v.replace(/[^\d]/g, "") } }));
  const toFix = (): DayFix => Object.fromEntries(Object.entries(f).map(([a, v]) => [a, Object.fromEntries(Object.entries(v).filter(([, x]) => x !== "").map(([k, x]) => [k, Number(x)]))]).filter(([, v]) => Object.keys(v).length));
  const total = apps.reduce((t, a) => t + calc(counts[a] || 0, rateOf.get(a), toFix()[a]).rs, 0);
  return (
    <div className={s.overlay} onClick={onClose}>
      <div className={s.modal} onClick={e => e.stopPropagation()}>
        <div className={s.modalHead}><h3>Edit {dayLabel(day)}</h3><button className={s.round} onClick={onClose} aria-label="Close"><X size={16} /></button></div>
        <p className={s.help}>Leave blank to use the bot&apos;s number. When the real partner report arrives, enter the actual Reported and Traded numbers.</p>
        <div className={s.dayGrid}>
          <span /><small>Opened</small><small>Reported</small><small>Traded</small>
          {apps.map(a => {
            const auto = calc(counts[a] || 0, rateOf.get(a), { opened: f[a].opened ? Number(f[a].opened) : undefined });
            return [
              <b key={a + "n"}><span className={s.dot} style={{ background: color(a) }} />{a}</b>,
              <input key={a + "o"} inputMode="numeric" placeholder={String(counts[a] || 0)} value={f[a].opened} onChange={e => set(a, "opened", e.target.value)} />,
              <input key={a + "r"} inputMode="numeric" placeholder={n1(auto.reported)} value={f[a].reported} onChange={e => set(a, "reported", e.target.value)} />,
              <input key={a + "t"} inputMode="numeric" placeholder={n1(auto.traded)} value={f[a].traded} onChange={e => set(a, "traded", e.target.value)} />,
            ];
          })}
        </div>
        <div className={s.dayTotal}>Expected for this day: <b>{inr(total)}</b></div>
        <div className={s.modalFoot}>
          <button className={s.ghost} onClick={() => setF(Object.fromEntries(apps.map(a => [a, { opened: "", reported: "", traded: "" }])))}><RotateCcw size={14} /> Reset to auto</button>
          <button className={s.primary} disabled={busy} onClick={async () => { setBusy(true); await onSave(toFix()); setBusy(false); }}>{busy ? "Saving…" : "Save"}</button>
        </div>
      </div>
    </div>
  );
}
