"use client";

import React from "react";
import { useQuery } from "@tanstack/react-query";
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { AppShell } from "@/components/AppShell";
import { ErrorBanner, LoadingState } from "@/components/StateFeedback";
import { StatusBadge } from "@/components/StatusBadge";
import { fetchStatusCount } from "@/lib/client-api";
import { NotificationStatus } from "@/lib/schemas";

const STATUSES: NotificationStatus[] = [
  "QUEUED",
  "PROCESSING",
  "RETRYING",
  "SENT",
  "FAILED",
];

const BAR_COLORS: Record<NotificationStatus, string> = {
  QUEUED: "#64748b",
  PROCESSING: "#2563eb",
  RETRYING: "#d97706",
  SENT: "#059669",
  FAILED: "#dc2626",
};

interface StatusCount {
  status: NotificationStatus;
  count: number;
}

export default function OverviewPage() {
  const { data, isLoading, isError, error, refetch, dataUpdatedAt } = useQuery<
    StatusCount[]
  >({
    queryKey: ["overview-status-counts"],
    queryFn: async () => {
      const counts = await Promise.all(
        STATUSES.map(async (status) => ({
          status,
          count: await fetchStatusCount(status),
        }))
      );
      return counts;
    },
    refetchInterval: 15000,
  });

  const total = data ? data.reduce((sum, item) => sum + item.count, 0) : 0;

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h1 className="text-2xl font-bold text-slate-900">Overview</h1>
            <p className="text-sm text-slate-600">
              Notification counts by status (auto-refreshes every 5s).
            </p>
          </div>
          {dataUpdatedAt ? (
            <span className="text-xs text-slate-500">
              Total: {total} &middot; Updated{" "}
              {new Date(dataUpdatedAt).toLocaleTimeString()}
            </span>
          ) : null}
        </div>

        {isError ? <ErrorBanner error={error} onRetry={() => refetch()} /> : null}

        {isLoading && !data ? (
          <LoadingState label="Loading status counts..." />
        ) : data ? (
          <>
            <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 lg:grid-cols-5">
              {data.map((item) => (
                <div
                  key={item.status}
                  className="rounded-lg border border-slate-200 bg-white p-4 shadow-xs"
                >
                  <div className="flex items-center justify-between">
                    <StatusBadge status={item.status} />
                  </div>
                  <p className="mt-3 text-3xl font-bold text-slate-900">
                    {item.count.toLocaleString()}
                  </p>
                </div>
              ))}
            </div>

            <div className="rounded-lg border border-slate-200 bg-white p-6 shadow-xs">
              <h2 className="mb-4 text-base font-semibold text-slate-900">
                Notifications by Status
              </h2>
              <div className="h-72 w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart
                    data={data}
                    margin={{ top: 8, right: 16, left: 0, bottom: 8 }}
                  >
                    <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                    <XAxis dataKey="status" tick={{ fontSize: 12 }} />
                    <YAxis allowDecimals={false} tick={{ fontSize: 12 }} />
                    <Tooltip />
                    <Bar dataKey="count" name="Notifications" radius={[4, 4, 0, 0]}>
                      {data.map((entry) => (
                        <Cell
                          key={entry.status}
                          fill={BAR_COLORS[entry.status]}
                        />
                      ))}
                    </Bar>
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>
          </>
        ) : null}
      </div>
    </AppShell>
  );
}
