import { NextResponse, type NextRequest } from "next/server";

// 8 Dec 2026: watch.thetask.tech shows the Watchdog page (wrong-reply alerts) at its root.
export function middleware(req: NextRequest) {
  const host = (req.headers.get("x-forwarded-host") || req.headers.get("host") || "").toLowerCase();
  if (host.startsWith("watch.") && req.nextUrl.pathname === "/") {
    const url = req.nextUrl.clone();
    url.pathname = "/watch";
    return NextResponse.rewrite(url);
  }
  return NextResponse.next();
}

export const config = { matcher: ["/"] };
