import { cookies } from "next/headers";
import { NextResponse } from "next/server";

export const API_KEY_COOKIE = "notifyhub_api_key";

export function getBackendBaseUrl(): string {
  return (process.env.NOTIFYHUB_API_URL || "http://localhost:8080").replace(/\/+$/, "");
}

export function cookieOptions(maxAgeSeconds = 60 * 60 * 24 * 7) {
  return {
    httpOnly: true,
    sameSite: "strict" as const,
    secure: process.env.NODE_ENV === "production",
    path: "/",
    maxAge: maxAgeSeconds,
  };
}

export async function proxyToBackend(
  backendPath: string,
  init: { method?: "GET" | "POST" } = {}
): Promise<NextResponse> {
  const cookieStore = await cookies();
  const apiKey = cookieStore.get(API_KEY_COOKIE)?.value;
  if (!apiKey) {
    return NextResponse.json(
      { code: "UNAUTHORIZED", message: "Not authenticated" },
      { status: 401 }
    );
  }

  try {
    const response = await fetch(`${getBackendBaseUrl()}${backendPath}`, {
      method: init.method ?? "GET",
      headers: {
        "X-API-Key": apiKey,
        Accept: "application/json",
      },
      cache: "no-store",
    });

    const text = await response.text();
    const headers = new Headers();
    const retryAfter = response.headers.get("Retry-After");
    if (retryAfter) {
      headers.set("Retry-After", retryAfter);
    }

    let data: unknown = null;
    if (text) {
      try {
        data = JSON.parse(text);
      } catch {
        data = { message: text };
      }
    }

    const nextResponse = NextResponse.json(data, {
      status: response.status,
      headers,
    });
    if (response.status === 401) {
      nextResponse.cookies.set(API_KEY_COOKIE, "", cookieOptions(0));
    }
    return nextResponse;
  } catch {
    return NextResponse.json(
      { code: "BAD_GATEWAY", message: "Could not reach NotifyHub backend" },
      { status: 502 }
    );
  }
}
