import { NextRequest, NextResponse } from "next/server";
import { API_KEY_COOKIE } from "@/lib/server-api";

const PROTECTED_PREFIXES = ["/overview", "/notifications", "/templates", "/webhooks"];

export function middleware(request: NextRequest): NextResponse {
  const { pathname } = request.nextUrl;
  const hasCookie = Boolean(request.cookies.get(API_KEY_COOKIE)?.value);

  if (pathname === "/") {
    return NextResponse.redirect(
      new URL(hasCookie ? "/overview" : "/login", request.url)
    );
  }

  if (PROTECTED_PREFIXES.some((prefix) => pathname.startsWith(prefix)) && !hasCookie) {
    return NextResponse.redirect(new URL("/login", request.url));
  }

  return NextResponse.next();
}

export const config = {
  matcher: ["/", "/overview/:path*", "/notifications/:path*", "/templates/:path*", "/webhooks/:path*"],
};
