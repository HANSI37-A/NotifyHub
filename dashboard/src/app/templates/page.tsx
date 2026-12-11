"use client";

import React from "react";
import { useQuery } from "@tanstack/react-query";
import { AppShell } from "@/components/AppShell";
import { EmptyState, ErrorBanner, LoadingState } from "@/components/StateFeedback";
import { fetchTemplates } from "@/lib/client-api";

export default function TemplatesPage() {
  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: ["templates"],
    queryFn: fetchTemplates,
  });

  return (
    <AppShell>
      <div className="space-y-6">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Templates</h1>
          <p className="text-sm text-slate-600">
            Read-only list of notification templates for your tenant.
          </p>
        </div>

        {isError ? <ErrorBanner error={error} onRetry={() => refetch()} /> : null}

        {isLoading && !data ? (
          <LoadingState label="Loading templates..." />
        ) : data && data.length === 0 ? (
          <EmptyState message="No templates found for this tenant." />
        ) : data ? (
          <div className="overflow-x-auto rounded-lg border border-slate-200 bg-white shadow-xs">
            <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
              <thead className="bg-slate-50 text-xs font-semibold uppercase text-slate-500">
                <tr>
                  <th className="px-4 py-3">Name</th>
                  <th className="px-4 py-3">Channel</th>
                  <th className="px-4 py-3">Subject</th>
                  <th className="px-4 py-3">Body</th>
                  <th className="px-4 py-3">Created</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {data.map((tpl) => (
                  <tr key={tpl.id} className="align-top hover:bg-slate-50">
                    <td className="px-4 py-3 font-medium text-slate-900 whitespace-nowrap">
                      {tpl.name}
                    </td>
                    <td className="px-4 py-3 text-slate-700 whitespace-nowrap">
                      {tpl.channel}
                    </td>
                    <td className="px-4 py-3 text-slate-700">
                      {tpl.subject ?? "—"}
                    </td>
                    <td className="max-w-md px-4 py-3 font-mono text-xs text-slate-600 break-words">
                      {tpl.body}
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-500 whitespace-nowrap">
                      {new Date(tpl.createdAt).toLocaleString()}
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
