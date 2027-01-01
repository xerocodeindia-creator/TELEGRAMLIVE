// 1 Jan 2027 (the admin): which account screen is on a client's screenshot? Only rules on the text that tesseract reads, no AI and no cost.
// December showed correct screenshots turned down by the picture AI: the Choice home page (it has no brand name on it) was called "Stocko",
// "Account Activation in Progress" was not accepted without "Hi <name>", and nothing worked while the OpenAI credit was over.
export type AccountScreen = { app: "choice" | "angel" | "upstox" | "5paisa" | "hdfc" | ""; proof: boolean; screen: string; id: string; rejected: boolean };

/** The client id next to its label. Tesseract mixes up 0/O/D, 1/I and S/$, so the shape is what counts: letters first, then at least four digits. */
function clientId(t: string): string {
  const m = t.match(/client\s*(?:[i1l]d|code)\s*[-:.|]{0,2}\s*([A-Z0-9$]{6,12})(?![A-Za-z0-9])/i); if (!m || (m[1].match(/\d/g) || []).length < 4) return "";
  const s = m[1].toUpperCase().replace(/^\$/, "S").replace(/^0/, "O"), a = (s.match(/^[A-Z]{1,4}/) || [""])[0]; if (!a) return "";
  const rest = s.slice(a.length).replace(/[IL]/g, "1").replace(/O/g, "0"); return /^\d{3,9}$/.test(rest) ? a + rest : "";
}

export function readAccount(raw: string): AccountScreen {
  const t = raw.replace(/\s+/g, " ").trim(), has = (r: RegExp) => r.test(t);
  const out = (app: AccountScreen["app"], proof: boolean, screen: string, id = ""): AccountScreen => ({ app, proof, screen, id, rejected: false });
  const none = out("", false, "");
  // Our own link page, and the sample pictures the bot itself sends.
  if (has(/the ?task (tracker|\.tech)|thetask\.tech|formtrac|you will earn|claim your reward|start earning now/i)) return none;
  if (has(/nazmul gazi|N50141397|AACN149205|shubham sharma|AAA?N480414|\bsample\b/i)) return none;
  if (has(/application rejected|rejection reason|kyc rejected/i)) return { ...none, screen: "rejected", rejected: true };
  const id = clientId(t);

  // ---- Choice FinX ----
  const choiceHome = [/search\s.{0,3}(nifty future|gold|infosys|mutual funds)/i, /buy your 1st stock/i, /expert picks/i, /our recommendations/i, /good to enter/i, /motisons|syncom formu/i, /f&?o\s+mutual funds\s+bond/i].filter(has).length;
  if (has(/account activation in progress/i) && !id) return out("choice", true, "Account Activation in Progress");
  if (has(/account is\s+almost ready/i) && has(/notify me|standard process/i)) return out("choice", true, "Account is almost ready, ready to invest in less than 24 hours");
  if (has(/one step away|just one last step/i) && has(/account setup/i) && has(/add funds/i)) return out("choice", true, "Account Setup, Add Funds");
  if (has(/my net\s*worth/i) && has(/invested\s*(amount)?/i) && has(/stocks & etf|overall|mutual funds/i) && has(/\bhi\s+[a-z]+|choice/i)) return out("choice", true, "My Net Worth, Invested Amount, Funds, Stocks & ETF, Mutual Funds, Bonds");
  const code = t.match(/\b(?:hi|hey|hello)\b.{2,60}?\b([A-Z]{1,4}\d{3,7})\b\s*switch account/i);
  if (code) return out("choice", true, "login page with the client code", code[1].toUpperCase());
  if (!id && has(/\bprofile\b/i) && has(/relationship manager details/i) && has(/personal details|client bo id|aadhaar no/i)) return out("choice", true, "Choice profile page");
  if (has(/few steps away/i) && has(/complete your account setup/i)) return out("choice", false, "Few Steps Away");
  if (choiceHome >= 2 && has(/current value/i) && has(/funds\s.{0,3}-?[\d.,]+.{0,8}low|funds\s.{0,12}add/i)) return out("choice", true, "app home with Current Value and Funds");
  if (choiceHome >= 2) return out("choice", false, "app home");

  // ---- Upstox, HDFC SKY, 5paisa ----
  if (has(/under review by nse/i) || has(/upstox/i) && has(/application (is )?submitted/i) && has(/congratulations|scrutiny in progress|application status/i)) return out("upstox", true, "Application submitted");
  if (has(/account set ?up in progress/i) && has(/while we set ?up your account/i)) return out("hdfc", true, "Account setup in progress");
  if (has(/setting up your account/i) && has(/trade ready|exchange registration/i)) return out("5paisa", true, "Setting up your account");

  // ---- Angel One ----
  if (has(/application status/i) && has(/application submitted/i) && has(/account ready for trading|account creat|application (under review|reviewed)/i)) return out("angel", true, "Application Status");
  const angel = has(/angel\s*one/i) || has(/manage account|demat (account )?details|bank accounts|pledge holdings|pay later|trading balance|refer & earn|know your authorised|know more about angel/i);
  if (id && angel && !has(/5\s*paisa|upstox|stocko|incred|hdfc|choice|groww|zerodha|dormant/i)) return out("angel", true, "Profile with Client ID", id);
  return none;
}

/** The same words the bot's own checks look for, so a correct screen goes the normal way (right task = done, other task = "this is Choice"). */
export function asAnalysis(s: AccountScreen): string {
  if (!s.app) return "";
  const N = { choice: "Choice FinX", angel: "Angel One", upstox: "Upstox", "5paisa": "5paisa Alpha", hdfc: "HDFC SKY" }[s.app];
  const seen = !s.proof ? s.screen + (s.screen === "Few Steps Away" ? "; Complete your account setup; Continue" : "")
    : s.app === "choice" ? "Hi user; " + (/^(Account Activation|Account is almost|Account Setup)/.test(s.screen) ? s.screen : "My Net Worth; Invested Amount; Funds; Stocks & ETF; Mutual Funds; Bonds")
    : s.app === "angel" ? (s.id ? `Profile page; Client ID ${s.id}` : "Application Status; Application Submitted")
    : s.app === "upstox" ? "Congratulations! Your application submitted; under review by NSE; 12-24 hours"
    : s.app === "hdfc" ? "HDFC SKY; Account set up in progress; My Net Worth; Your assets" : "Setting up your account; trade ready; Demat Setup; Exchange Registration";
  const next = s.proof ? "" : s.screen === "Few Steps Away"
    ? "\nNext step: Choice FinX account abhi poora nahi hua. App mein Continue dabao, bache hue steps poore karo, phir home page ka screenshot bhejo."
    : "\nNext step: Ye Choice FinX app ka home page hai. Sabse upar tak scroll karke Account Setup ya Account Activation wala hissa dikhao aur uska screenshot bhejo.";
  return `App/site identity: ${N}\nVisible text/status: ${seen}\nSample/reference watermark: NO\n${s.app === "upstox" && s.proof ? "Upstox proof: YES\n" : ""}Conclusion: ${s.proof ? "VALID" : "INVALID"}${next}`;
}
