import { NextResponse, type NextRequest } from "next/server";

import { accessCookieName } from "@/lib/auth-cookie";

export function proxy(request: NextRequest) {
  const loggedIn = Boolean(request.cookies.get(accessCookieName)?.value);
  const { pathname } = request.nextUrl;
  const authPage = pathname === "/login" || pathname === "/register";

  if (!loggedIn && (pathname.startsWith("/documents") || pathname.startsWith("/chat"))) {
    return NextResponse.redirect(new URL("/login", request.url));
  }
  if (loggedIn && authPage) {
    return NextResponse.redirect(new URL("/documents", request.url));
  }
  return NextResponse.next();
}

export const config = {
  matcher: ["/login", "/register", "/documents", "/documents/:path*", "/chat", "/chat/:path*"],
};
