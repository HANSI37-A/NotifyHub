import { NextRequest, NextResponse } from "next/server";
import { z } from "zod";
import { API_KEY_COOKIE, cookieOptions, getBackendBaseUrl } from "@/lib/server-api";

const LoginBodySchema = z.object({
  apiKey: z.string().trim().min(1, "API key is required"),
});

export async function POST(request: NextRequest): Promise<NextResponse> {
  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return NextResponse.json(
      { code: "BAD_REQUEST", message: "Invalid JSON body" },
      { status: 400 }
    );
  }

  const parsed = LoginBodySchema.safeParse(body);
  if (!parsed.success) {
    return NextResponse.json(
      { code: "BAD_REQUEST", message: "Please enter your API key" },
      { status: 400 }
    );
  }

  const apiKey = parsed.data.apiKey;
  try {
    const backendResponse = await fetch(`${getBackendBaseUrl()}/v1/templates`, {
      method: "GET",
      headers: {
        "X-API-Key": apiKey,
        Accept: "application/json",
      },
      cache: "no-store",
    });

    if (backendResponse.status === 401) {
      return NextResponse.json(
        { code: "UNAUTHORIZED", message: "Invalid API key" },
        { status: 401 }
      );
    }

    if (backendResponse.status === 429) {
      const retryAfter = backendResponse.headers.get("Retry-After") ?? "5";
      return NextResponse.json(
        { code: "RATE_LIMITED", message: `Slow down, retry in ${retryAfter} seconds` },
        { status: 429, headers: { "Retry-After": retryAfter } }
      );
    }

    if (!backendResponse.ok) {
      return NextResponse.json(
        { code: "BACKEND_ERROR", message: `Backend returned HTTP ${backendResponse.status}` },
        { status: 502 }
      );
    }

    const response = NextResponse.json({ ok: true }, { status: 200 });
    response.cookies.set(API_KEY_COOKIE, apiKey, cookieOptions());
    return response;
  } catch {
    return NextResponse.json(
      { code: "BAD_GATEWAY", message: "Could not reach NotifyHub backend" },
      { status: 502 }
    );
  }
}
