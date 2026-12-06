import Link from "next/link";
export const metadata={title:"Terms & Conditions"};
// Full Terms & Conditions for all campaign forms (3 Dec 2026). Written for our process: user fills the form,
// opens a new account with the partner company, we confirm through the partner's tracking, reward is paid by UPI.
const UPDATED="3 December 2026";
const S:[string,string[]][]=[
 ["1. Acceptance of Terms",[
  "By filling any offer form on this website, or taking part in any of our offers, you agree to these Terms & Conditions and to our Privacy Policy. If you do not agree, please do not use the offer.",
 ]],
 ["2. Eligibility",[
  "You must be at least 18 years old and an Indian resident who can legally open the account offered.",
  "Each offer is only for new customers of the partner company (for example a broker or bank). If you already have an account with that company, you are not eligible.",
  "One reward per person, per mobile number, per offer.",
 ]],
 ["3. How the Offer Works",[
  "You fill the form with your own correct name and mobile number and are sent to the partner company's website or app.",
  "You open the account on your own free will, directly with the partner company. We do not open accounts for you and are not a party to your account.",
  "Some offers have extra steps (for example app login, account activation or a small first transaction). These steps are shown to you before you start and are optional.",
  "We may contact you on Telegram, WhatsApp or SMS about your sign-up and reward.",
 ]],
 ["4. Rewards & Cashback — No Guarantee",[
  "The reward amount shown on the offer page is the maximum you may receive. It is not a promise or guarantee of payment.",
  "A reward is given only if the partner company tracks your account and confirms it to us as a valid new account. If your sign-up is not tracked or not confirmed by the company for any reason (wrong link, different device or browser, ad-blocker, cleared cookies, existing account, incomplete KYC, rejection by the company, or anything else), we are not required to pay any reward.",
  "Even when a sign-up is tracked, paying a reward is fully at our discretion. We may refuse, hold, reduce or cancel any reward for any reason, including suspected fraud, duplicate or incorrect details, misuse of the offer, or any other issue, and our decision is final.",
  "The partner company's decision on whether an account is valid is final and binding.",
  "Rewards already paid may be recovered if the partner company later reverses or rejects the account.",
 ]],
 ["5. Payment of Rewards",[
  "Approved rewards are paid only to a UPI ID in your own name, usually within 24–48 hours after confirmation from the partner company, but it can take longer.",
  "We are not responsible for delays caused by the partner company, banks or UPI apps, or by a wrong UPI ID given by you.",
  "We will never ask for your OTP, password, MPIN, UPI PIN, CVV or full bank details. Never share these with anyone.",
 ]],
 ["6. Tracking",[
  "Offers are tracked with links, cookies and similar technology of us and the partner company. Do not block, change or interfere with tracking.",
  "We are not responsible if tracking fails for reasons outside our control.",
 ]],
 ["7. Fraud & Misuse",[
  "Fake or duplicate sign-ups, using another person's details, multiple accounts, bots, VPNs, self-referral or any trick to get rewards are not allowed.",
  "In such cases all rewards are cancelled, and we may block you from all future offers and report it where required by law.",
 ]],
 ["8. Your Account with the Partner Company",[
  "Your account, its charges, investments and any trading are between you and the partner company. Investments in securities markets are subject to market risks; read all related documents carefully.",
  "We do not give investment advice and are not responsible for any loss, charges or issues with your account.",
 ]],
 ["9. No Warranties",[
  "Offers are provided \"as is\". Offers, reward amounts and steps can change, pause or end at any time without notice.",
 ]],
 ["10. Limitation of Liability",[
  "To the maximum extent allowed by law, we are not liable for any indirect or consequential loss. Our total liability for any claim is limited to the reward amount shown for that offer.",
 ]],
 ["11. Changes to These Terms",[
  "We may update these Terms at any time. The latest version is always on this page, and continuing to use an offer means you accept the updated Terms.",
 ]],
 ["12. Governing Law",[
  "These Terms are governed by the laws of India. Any dispute is subject to the courts of Dehradun, Uttarakhand.",
 ]],
 ["13. Contact",[
  "For any question about an offer or your reward, message us in the same Telegram chat where you received the offer link.",
 ]],
];
export default function Terms(){return <main className="publicwrap fmwrap"><div className="fmcol fmlegal">
<h1>Terms &amp; Conditions</h1><p className="fmlegalmeta">Last updated: {UPDATED}</p>
{S.map(([h,ps])=><section key={h} className="fmsection"><h2>{h}</h2>{ps.length>1?<ul className="fmterms">{ps.map((p,i)=><li key={i}>{p}</li>)}</ul>:<p className="fmlegalp">{ps[0]}</p>}</section>)}
<p className="fmlegalmeta">By taking part in any offer you confirm you have read and agreed to these Terms. See also our <Link href="/privacy">Privacy Policy</Link>.</p>
</div></main>}
