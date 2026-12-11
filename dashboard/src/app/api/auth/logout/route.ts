import { NextResponse } from "next/server";
import { API_KEY_COOKIE, cookieOptions } from "@/lib/server-api";

export async function POST(): Promise<NextResponse> {
  const response = NextResponse.json({ ok: true }, { status: 200 });
  response.cookies.set(API_KEY_COOKIE, "", cookieOptions(0));
  return response;
}
