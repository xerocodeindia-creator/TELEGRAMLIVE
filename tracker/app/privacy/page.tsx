import Link from "next/link";
export const metadata={title:"Privacy Policy"};
const UPDATED="3 December 2026";
const S:[string,string[]][]=[
 ["1. Introduction",[
  "This Privacy Policy explains what information we collect when you fill an offer form on this website, how we use it, and your choices. By using our offers you agree to this policy.",
 ]],
 ["2. Information We Collect",[
  "Details you enter in the offer form (usually your name and mobile number, sometimes other fields shown on the form).",
  "Your Telegram user ID if you came from our Telegram chat, and your UPI ID if you share it to receive a reward.",
  "Tracking details such as click ID, campaign / affiliate IDs, device and browser information, and the time you submitted the form.",
  "Screenshots or messages you send us as proof of account opening or for support.",
 ]],
 ["3. How We Use Your Information",[
  "To track your sign-up with the partner company and check whether it is valid.",
  "To process and pay rewards to you.",
  "To contact you about your sign-up, reward or support request.",
  "To prevent fraud, duplicate sign-ups and misuse of offers.",
  "To improve our offers and to follow the law.",
 ]],
 ["4. Tracking & Rewards",[
  "Your sign-up is matched using tracking links and IDs shared with the partner company. If tracking fails, a reward may not be given.",
  "The partner company decides whether an account is valid, and paying any reward remains at our discretion as explained in our Terms & Conditions.",
 ]],
 ["5. Sharing of Information",[
  "With the partner company of the offer, only as needed to track and confirm your sign-up.",
  "With payment / UPI service providers, only to send your reward.",
  "With government authorities when required by law.",
  "We do not sell your personal information to anyone.",
 ]],
 ["6. Information We Never Ask For",[
  "We never ask for or store your OTP, password, MPIN, UPI PIN, card CVV, PAN, Aadhaar or full bank account details. If anyone asks for these in our name, do not share them.",
 ]],
 ["7. Cookies",[
  "We and the partner companies use cookies and similar technology to track offer clicks and sign-ups. Blocking them may stop your sign-up from being tracked.",
 ]],
 ["8. Data Security & Retention",[
  "We use reasonable security to protect your information. We keep it only as long as needed for tracking, rewards, fraud checks and legal needs, and then delete it.",
 ]],
 ["9. Your Rights",[
  "You can ask us to show, correct or delete your information, or withdraw your consent, by messaging us in the Telegram chat where you got the offer. Deleting your data may stop a pending reward.",
 ]],
 ["10. Children",[
  "Our offers are only for people aged 18 and above. We do not knowingly collect information from anyone under 18.",
 ]],
 ["11. Third-Party Websites",[
  "After the form you are sent to the partner company's website or app. Their own privacy policy applies there; we are not responsible for it.",
 ]],
 ["12. Changes to This Policy",[
  "We may update this policy at any time. The latest version is always on this page.",
 ]],
 ["13. Governing Law & Contact",[
  "This policy is governed by the laws of India. For privacy questions or complaints, message us in the same Telegram chat where you received the offer link. We aim to reply within 7 days.",
 ]],
];
export default function Privacy(){return <main className="publicwrap fmwrap"><div className="fmcol fmlegal">
<h1>Privacy Policy</h1><p className="fmlegalmeta">Last updated: {UPDATED}</p>
{S.map(([h,ps])=><section key={h} className="fmsection"><h2>{h}</h2>{ps.length>1?<ul className="fmterms">{ps.map((p,i)=><li key={i}>{p}</li>)}</ul>:<p className="fmlegalp">{ps[0]}</p>}</section>)}
<p className="fmlegalmeta">See also our <Link href="/terms">Terms &amp; Conditions</Link>.</p>
</div></main>}
