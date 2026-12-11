"use client";

import React from "react";
import { Attempt } from "@/lib/schemas";

export function AttemptTimeline({ attempts }: { attempts: Attempt[] }) {
  if (attempts.length === 0) {
    return (
      <div className="rounded-lg border border-dashed border-slate-300 bg-slate-50 p-6 text-center text-sm text-slate-500">
        No delivery attempts recorded yet.
      </div>
    );
  }

  return (
    <ol className="space-y-4">
      {attempts.map((attempt) => {
        const isSuccess = attempt.status === "SUCCESS";
        return (
          <li
            key={attempt.attemptNo}
            className="rounded-lg border border-slate-200 bg-white p-4 shadow-xs"
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-2.5">
                <span className="text-sm font-semibold text-slate-900">
                  Attempt #{attempt.attemptNo}
                </span>
                <span
                  className={`inline-flex items-center rounded-full border px-2 py-0.5 text-xs font-medium ${
                    isSuccess
                      ? "border-emerald-300 bg-emerald-50 text-emerald-700"
                      : "border-red-300 bg-red-50 text-red-700"
                  }`}
                >
                  {attempt.status}
                </span>
              </div>
              <time
                dateTime={attempt.attemptedAt}
                className="text-xs text-slate-500"
              >
                {new Date(attempt.attemptedAt).toLocaleString()}
              </time>
            </div>
            {attempt.errorMessage ? (
              <p className="mt-2 rounded bg-red-50 px-3 py-2 font-mono text-xs text-red-800">
                {attempt.errorMessage}
              </p>
            ) : null}
          </li>
        );
      })}
    </ol>
  );
}
