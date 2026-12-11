"use client";

import React, { useState } from "react";
import { NotificationStatus } from "@/lib/schemas";

interface ReplayButtonProps {
  status: NotificationStatus;
  onConfirmReplay: () => Promise<void> | void;
  isPending?: boolean;
}

export function ReplayButton({
  status,
  onConfirmReplay,
  isPending = false,
}: ReplayButtonProps) {
  const [confirming, setConfirming] = useState(false);

  if (status !== "FAILED") {
    return null;
  }

  if (!confirming) {
    return (
      <button
        type="button"
        onClick={() => setConfirming(true)}
        disabled={isPending}
        className="rounded-md bg-slate-900 px-4 py-2 text-sm font-medium text-white hover:bg-slate-800 disabled:opacity-50"
      >
        Replay
      </button>
    );
  }

  return (
    <div className="flex items-center gap-2 rounded-md border border-amber-300 bg-amber-50 px-3 py-1.5">
      <span className="text-xs font-medium text-amber-900">
        Queue this notification for delivery again?
      </span>
      <button
        type="button"
        onClick={async () => {
          await onConfirmReplay();
          setConfirming(false);
        }}
        disabled={isPending}
        className="rounded bg-red-600 px-2.5 py-1 text-xs font-semibold text-white hover:bg-red-700 disabled:opacity-50"
      >
        {isPending ? "Replaying..." : "Confirm Replay"}
      </button>
      <button
        type="button"
        onClick={() => setConfirming(false)}
        disabled={isPending}
        className="rounded border border-slate-300 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
      >
        Cancel
      </button>
    </div>
  );
}
