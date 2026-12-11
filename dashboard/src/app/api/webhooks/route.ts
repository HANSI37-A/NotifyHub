import { NextResponse } from "next/server";
import { proxyToBackend } from "@/lib/server-api";

export async function GET(): Promise<NextResponse> {
  return proxyToBackend("/v1/webhook-endpoints");
}
