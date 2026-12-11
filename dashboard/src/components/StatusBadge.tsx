"use client";

import React from "react";
import { NotificationStatus } from "@/lib/schemas";

const STATUS_STYLES: Record<NotificationStatus, string> = {
  QUEUED: "bg-slate-100 text-slate-700 border-slate-300",
  PROCESSING: "bg-blue-100 text-blue-800 border-blue-300",
  RETRYING: "bg-amber-100 text-amber-800 border-amber-300",
  SENT: "bg-emerald-100 text-emerald-800 border-emerald-300",
  FAILED: "bg-red-100 text-red-800 border-red-300",
};

export function StatusBadge({ status }: { status: NotificationStatus }) {
  return (
    <span
      className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold ${STATUS_STYLES[status]}`}
    >
      {status}
    </span>
  );
}
