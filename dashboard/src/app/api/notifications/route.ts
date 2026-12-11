import { NextRequest, NextResponse } from "next/server";
import { proxyToBackend } from "@/lib/server-api";

export async function GET(request: NextRequest): Promise<NextResponse> {
  const { searchParams } = request.nextUrl;
  const query = new URLSearchParams();

  const status = searchParams.get("status");
  const channel = searchParams.get("channel");
  const page = searchParams.get("page") ?? "0";
  const size = searchParams.get("size") ?? "20";

  if (status) query.set("status", status);
  if (channel) query.set("channel", channel);
  query.set("page", page);
  query.set("size", size);

  return proxyToBackend(`/v1/notifications?${query.toString()}`);
}
