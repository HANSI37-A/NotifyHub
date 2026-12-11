import { NextRequest, NextResponse } from "next/server";
import { proxyToBackend } from "@/lib/server-api";

export async function GET(
  _request: NextRequest,
  context: { params: Promise<{ id: string }> }
): Promise<NextResponse> {
  const { id } = await context.params;
  return proxyToBackend(`/v1/notifications/${encodeURIComponent(id)}`);
}
