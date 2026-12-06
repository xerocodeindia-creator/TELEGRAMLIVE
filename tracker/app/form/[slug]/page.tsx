"use client";
import {useEffect,useState} from "react";
type FormData={slug:string;name:string;headline:string;logo_url?:string|null;fields:{name:string;label:string;type:string;required:boolean;options?:string[]}[]};

// Campaign page (3 Dec 2026): brand logo + name come from the form's name/slug (Angel One, Bajaj, Choice…),
// so every new form gets it automatically. An uploaded logo_url always wins. Form fields + submit button unchanged.
const REWARD="₹500";
const SUPPORT_URL=""; // set a Telegram / WhatsApp / mailto link to show the "Need help" button
const BRANDS:{keys:RegExp;name:string;domain:string}[]=[
 {keys:/angel/i,name:"Angel One",domain:"angelone.in"},
 {keys:/bajaj/i,name:"Bajaj Broking",domain:"bajajbroking.in"},
 {keys:/choice/i,name:"Choice FinX",domain:"choiceindia.com"},
 {keys:/hdfc/i,name:"HDFC SKY",domain:"hdfcsky.com"},
 {keys:/axis/i,name:"Axis Direct",domain:"axisdirect.in"},
 {keys:/zerodha/i,name:"Zerodha",domain:"zerodha.com"},
 {keys:/upstox/i,name:"Upstox",domain:"upstox.com"},
 {keys:/groww/i,name:"Groww",domain:"groww.in"},
 {keys:/dhan/i,name:"Dhan",domain:"dhan.co"},
 {keys:/5\s?paisa|fivepaisa/i,name:"5paisa",domain:"5paisa.com"},
 {keys:/kotak/i,name:"Kotak Neo",domain:"kotaksecurities.com"},
 {keys:/motilal/i,name:"Motilal Oswal",domain:"motilaloswal.com"},
 {keys:/icici/i,name:"ICICI Direct",domain:"icicidirect.com"},
 {keys:/sharekhan/i,name:"Sharekhan",domain:"sharekhan.com"},
 {keys:/paytm/i,name:"Paytm Money",domain:"paytmmoney.com"},
 {keys:/m\.?stock|mirae/i,name:"m.Stock",domain:"mstock.com"},
 {keys:/fyers/i,name:"Fyers",domain:"fyers.in"},
 {keys:/sbi/i,name:"SBI Securities",domain:"sbisecurities.in"},
];
function brandOf(f:FormData){const s=f.name+" "+f.slug;const b=BRANDS.find(x=>x.keys.test(s));
 const name=b?b.name:f.name.replace(/\s+(by|aswal|laxkar|ashish|miraj|dhruv)\b.*$/i,"").trim()||f.name;
 const logo=f.logo_url||(b?"https://icons.duckduckgo.com/ip3/"+b.domain+".ico":"");return {name,logo}}

const STEPS=(app:string)=>[
 {t:"Fill your details",d:"Enter your name and mobile number above and submit."},
 {t:"Open your new account",d:`Register on ${app} with your mobile number, email and basic details.`},
 {t:"Complete verification",d:"Finish KYC / verification. Skip any optional add-ons."},
 {t:"Done ✅",d:`Your ${REWARD} reward is processed within 24–48 hours after confirmation.`,done:true},
];
const TERMS=(app:string)=>[
 `Offer valid only for new ${app} users. Existing accounts are not eligible.`,
 "Use your own correct name and mobile number. One reward per person / mobile number.",
 `The reward is given only if ${app} tracks and confirms your new account. Untracked sign-ups are not paid.`,
 "Paying any reward is at our sole discretion — we may refuse or cancel a reward for any reason.",
 "Incomplete, duplicate or fake sign-ups are rejected.",
 "We never ask for your OTP, password, UPI PIN or bank details.",
 "The offer can be changed or stopped at any time without notice.",
];

export default function PublicForm({params}:{params:Promise<{slug:string}>}){const [slug,setSlug]=useState("");const [form,setForm]=useState<FormData|null>(null);const [values,setValues]=useState<Record<string,string>>({});const [tracking,setTracking]=useState<Record<string,string>>({});const [error,setError]=useState("");const [busy,setBusy]=useState(false);const [done,setDone]=useState(false);
const [agree,setAgree]=useState(true);const [logoOk,setLogoOk]=useState(true);
useEffect(()=>{params.then(p=>setSlug(p.slug))},[params]);
useEffect(()=>{if(!slug)return;const q=new URLSearchParams(window.location.search),t:Record<string,string>={};["aff_id","sub_aff_id","click_id","utm_source","utm_medium","utm_campaign","utm_content","fbclid","tg"].forEach(k=>{const v=q.get(k);if(v)t[k]=v});setTracking(t);fetch("/api/public/forms/"+encodeURIComponent(slug)).then(r=>r.json()).then(d=>{if(d.form)setForm(d.form);else setError(d.error||"Form unavailable")}).catch(()=>setError("Unable to load form"))},[slug]);
async function submit(e:React.FormEvent){e.preventDefault();if(!agree){setError("Please accept the Privacy Policy and Terms & Conditions.");return}setBusy(true);setError("");try{const r=await fetch("/api/leads",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({slug,fields:values,...tracking})});const d=await r.json();if(!r.ok)throw Error(d.error);setDone(true);if(d.redirect_url)window.setTimeout(()=>{window.location.href=d.redirect_url},1200)}catch(e){setError(e instanceof Error?e.message:"Submission failed")}finally{setBusy(false)}}
const b=form?brandOf(form):null;
const fieldsUi=form?<form onSubmit={submit} style={{display:"grid",gap:16,marginTop:18}}>{(form.fields||[]).map(f=><div className="field" key={f.name}><label>{f.label.toUpperCase()}</label>{f.type==="select"?<select required={f.required} value={values[f.name]||""} onChange={e=>setValues(v=>({...v,[f.name]:e.target.value}))}><option value="">Select {f.label.toLowerCase()}</option>{(f.options||[]).map(option=><option key={option} value={option}>{option}</option>)}</select>:f.type==="textarea"?<textarea required={f.required} value={values[f.name]||""} onChange={e=>setValues(v=>({...v,[f.name]:e.target.value}))} placeholder={"Enter "+f.label.toLowerCase()}/>:<input required={f.required} type={f.type==="tel"?"tel":(["text","email","number","date"].includes(f.type)?f.type:"text")} inputMode={f.type==="tel"?"numeric":undefined} maxLength={f.type==="tel"?10:undefined} pattern={f.type==="tel"?"[6-9][0-9]{9}":undefined} value={values[f.name]||""} onChange={e=>setValues(v=>({...v,[f.name]:f.type==="tel"?e.target.value.replace(/\D/g,"").slice(0,10):e.target.value}))} placeholder={f.type==="tel"?"Enter 10-digit mobile number":"Enter "+f.label.toLowerCase()}/>}</div>)}<label className="fmagree"><input type="checkbox" checked={agree} onChange={e=>setAgree(e.target.checked)}/><span>By continuing, you agree to our <a href="/privacy" target="_blank" rel="noreferrer">Privacy Policy</a> and <a href="/terms" target="_blank" rel="noreferrer">Terms &amp; Conditions</a></span></label><button className="btn publicsubmit" disabled={busy}>{busy?"Please wait…":"Send OTP"} <span aria-hidden="true">→</span></button></form>:null;
return <main className="publicwrap fmwrap"><div className="fmcol">
{!form?<section className="publiccard"><p>{error||"Loading…"}</p></section>:<>
<section className="fmbanner"><div className="fmbannertop">{b!.logo&&logoOk?<img className="fmlogo" src={b!.logo} alt={b!.name+" logo"} onError={()=>setLogoOk(false)} onLoad={e=>{if((e.currentTarget as HTMLImageElement).naturalWidth<=16)setLogoOk(false)}}/>:<div className="fmlogo fmlogotext">{b!.name.slice(0,1)}</div>}<h1 className="fmtitle">{b!.name}</h1><span className="fmverified"><i>✓</i> Verified</span></div><div className="fmrewardlabel">You Will Earn</div><div className="fmrewardrow"><span className="fmrewardamt">{REWARD}</span><span className="fmrewardpill">Cashback</span></div></section><p className="fmclaim">Complete the steps below &amp; claim your reward 🎉</p>
<section className="publiccard fmcard">{done?<><h2>Thank you!</h2><p>Your details have been submitted successfully. Redirecting…</p></>:<><div className="publicaccent"/><div className="fmcardtitle">Where should we send it?</div><p className="fmcardsub">Fill your details to receive your reward.</p>{fieldsUi}</>}{error&&<p className="publicerror">{error}</p>}</section>
<section className="fmsection"><h2>How to Avail This Offer</h2><div className="fmsteps">{STEPS(b!.name).map((s,i)=><div key={i} className={"fmstep"+(s.done?" fmstepdone":"")}><div className="fmstepno">{s.done?"✓":i+1}</div><div><div className="fmstept">{s.t}</div><div className="fmstepd">{s.d}</div></div></div>)}</div></section>
<details className="fmsection fmfold" id="terms"><summary><h2>Terms &amp; Conditions</h2><span className="fmchev">⌄</span></summary><ul className="fmterms">{TERMS(b!.name).map((t,i)=><li key={i}>{t}</li>)}</ul><a className="fmfull" href="/terms" target="_blank" rel="noreferrer">Read full Terms &amp; Conditions →</a></details>
<details className="fmsection fmfold" id="privacy"><summary><h2>Privacy Policy</h2><span className="fmchev">⌄</span></summary><ul className="fmterms"><li>We collect only the details in this form (name, mobile number) to track your sign-up and send your reward.</li><li>Your details are shared only with the partner company for this offer, never sold.</li><li>We never ask for your OTP, password, UPI PIN or bank details.</li></ul><a className="fmfull" href="/privacy" target="_blank" rel="noreferrer">Read full Privacy Policy →</a></details>
<section className="fmsection fmhelp"><h2>Need Help?</h2><p>We&apos;re here for you. {SUPPORT_URL?"Reach our support team anytime.":"Message us on the same chat where you got this link."}</p>{SUPPORT_URL&&<a className="btn secondary fmhelpbtn" href={SUPPORT_URL} target="_blank" rel="noreferrer">Contact Support</a>}</section>
</>}
</div>
</main>}
