"use client";

import React, { useState } from "react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { AppShell } from "@/components/AppShell";
import { EmptyState, ErrorBanner, LoadingState } from "@/components/StateFeedback";
import { StatusBadge } from "@/components/StatusBadge";
import { fetchNotifications } from "@/lib/client-api";
import { Channel, NotificationStatus } from "@/lib/schemas";

const STATUS_OPTIONS: Array<"" | NotificationStatus> = [
  "",
  "QUEUED",
  "PROCESSING",
  "RETRYING",
  "SENT",
  "FAILED",
];

const CHANNEL_OPTIONS: Array<"" | Channel> = ["", "EMAIL", "WEBHOOK"];

export default function NotificationsPage() {
  const [status, setStatus] = useState<"" | NotificationStatus>("");
  const [channel, setChannel] = useState<"" | Channel>("");
  const [page, setPage] = useState(0);
  const size = 20;

  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: ["notifications", status, channel, page, size],
    queryFn: () =>
      fetchNotifications({
        status: status || undefined,
        channel: channel || undefined,
        page,
        size,
      }),
    refetchInterval: 15000,
  });

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <h1 className="text-2xl font-bold text-slate-900">Notifications</h1>
            <p className="text-sm text-slate-600">
              Live notification queue and delivery status (polls every 5s).
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-3">
            <label className="flex flex-col text-xs font-medium text-slate-600">
              Status
              <select
                value={status}
                onChange={(e) => {
                  setStatus(e.target.value as "" | NotificationStatus);
                  setPage(0);
                }}
                className="mt-1 rounded-md border border-slate-300 bg-white px-3 py-1.5 text-sm text-slate-900"
              >
                <option value="">All statuses</option>
                {STATUS_OPTIONS.filter(Boolean).map((s) => (
                  <option key={s} value={s}>
                    {s}
                  </option>
                ))}
              </select>
            </label>

            <label className="flex flex-col text-xs font-medium text-slate-600">
              Channel
              <select
                value={channel}
                onChange={(e) => {
                  setChannel(e.target.value as "" | Channel);
                  setPage(0);
                }}
                className="mt-1 rounded-md border border-slate-300 bg-white px-3 py-1.5 text-sm text-slate-900"
              >
                <option value="">All channels</option>
                {CHANNEL_OPTIONS.filter(Boolean).map((c) => (
                  <option key={c} value={c}>
                    {c}
                  </option>
                ))}
              </select>
            </label>
          </div>
        </div>

        {isError ? <ErrorBanner error={error} onRetry={() => refetch()} /> : null}

        {isLoading && !data ? (
          <LoadingState label="Loading notifications..." />
        ) : data && data.items.length === 0 ? (
          <EmptyState message="No notifications match the current filters." />
        ) : data ? (
          <>
            <div className="overflow-x-auto rounded-lg border border-slate-200 bg-white shadow-xs">
              <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase text-slate-500">
                  <tr>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3">Channel</th>
                    <th className="px-4 py-3">Recipient</th>
                    <th className="px-4 py-3">Attempts</th>
                    <th className="px-4 py-3">Created</th>
                    <th className="px-4 py-3 text-right">Details</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {data.items.map((item) => (
                    <tr key={item.id} className="hover:bg-slate-50">
                      <td className="px-4 py-3 whitespace-nowrap">
                        <StatusBadge status={item.status} />
                      </td>
                      <td className="px-4 py-3 font-medium text-slate-700 whitespace-nowrap">
                        {item.channel}
                      </td>
                      <td className="px-4 py-3 font-mono text-xs text-slate-700">
                        {item.recipient}
                      </td>
                      <td className="px-4 py-3 text-slate-700 whitespace-nowrap">
                        {item.attemptCount}
                      </td>
                      <td className="px-4 py-3 text-xs text-slate-500 whitespace-nowrap">
                        {new Date(item.createdAt).toLocaleString()}
                      </td>
                      <td className="px-4 py-3 text-right whitespace-nowrap">
                        <Link
                          href={`/notifications/${item.id}`}
                          className="text-xs font-semibold text-slate-900 underline hover:text-slate-700"
                        >
                          View
                        </Link>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div className="flex items-center justify-between text-sm text-slate-600">
              <span>
                Page {data.page + 1} of {Math.max(1, data.totalPages)} (
                {data.totalElements.toLocaleString()} total)
              </span>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  disabled={data.page <= 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  className="rounded-md border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-40"
                >
                  Previous
                </button>
                <button
                  type="button"
                  disabled={data.page + 1 >= data.totalPages}
                  onClick={() => setPage((p) => p + 1)}
                  className="rounded-md border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-40"
                >
                  Next
                </button>
              </div>
            </div>
          </>
        ) : null}
      </div>
    </AppShell>
  );
}
