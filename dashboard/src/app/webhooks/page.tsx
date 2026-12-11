"use client";

import React from "react";
import { useQuery } from "@tanstack/react-query";
import { AppShell } from "@/components/AppShell";
import { EmptyState, ErrorBanner, LoadingState } from "@/components/StateFeedback";
import { fetchWebhooks } from "@/lib/client-api";

export default function WebhooksPage() {
  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: ["webhooks"],
    queryFn: fetchWebhooks,
  });

  return (
    <AppShell>
      <div className="space-y-6">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Webhook Endpoints</h1>
          <p className="text-sm text-slate-600">
            Read-only list of registered webhook endpoints. Signing secrets are
            never displayed.
          </p>
        </div>

        {isError ? <ErrorBanner error={error} onRetry={() => refetch()} /> : null}

        {isLoading && !data ? (
          <LoadingState label="Loading webhook endpoints..." />
        ) : data && data.length === 0 ? (
          <EmptyState message="No webhook endpoints registered for this tenant." />
        ) : data ? (
          <div className="overflow-x-auto rounded-lg border border-slate-200 bg-white shadow-xs">
            <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
              <thead className="bg-slate-50 text-xs font-semibold uppercase text-slate-500">
                <tr>
                  <th className="px-4 py-3">Endpoint ID</th>
                  <th className="px-4 py-3">URL</th>
                  <th className="px-4 py-3">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {data.map((endpoint) => (
                  <tr key={endpoint.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-mono text-xs text-slate-700 whitespace-nowrap">
                      {endpoint.id}
                    </td>
                    <td className="px-4 py-3 font-mono text-xs text-slate-900 break-all">
                      {endpoint.url}
                    </td>
                    <td className="px-4 py-3 whitespace-nowrap">
                      <span
                        className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold ${
                          endpoint.active
                            ? "border-emerald-300 bg-emerald-50 text-emerald-800"
                            : "border-slate-300 bg-slate-100 text-slate-600"
                        }`}
                      >
                        {endpoint.active ? "ACTIVE" : "INACTIVE"}
                      </span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : null}
      </div>
    </AppShell>
  );
}
