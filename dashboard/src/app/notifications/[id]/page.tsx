"use client";

import React from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AppShell } from "@/components/AppShell";
import { AttemptTimeline } from "@/components/AttemptTimeline";
import { ReplayButton } from "@/components/ReplayButton";
import { ErrorBanner, LoadingState } from "@/components/StateFeedback";
import { StatusBadge } from "@/components/StatusBadge";
import { useToast } from "@/components/ToastProvider";
import {
  fetchNotificationDetail,
  replayNotification,
} from "@/lib/client-api";

export default function NotificationDetailPage() {
  const params = useParams<{ id: string }>();
  const id = params.id;
  const queryClient = useQueryClient();
  const { showToast } = useToast();

  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: ["notification-detail", id],
    queryFn: () => fetchNotificationDetail(id),
    refetchInterval: 15000,
  });

  const replayMutation = useMutation({
    mutationFn: () => replayNotification(id),
    onSuccess: async () => {
      showToast("success", "Notification queued for replay.");
      await queryClient.invalidateQueries({
        queryKey: ["notification-detail", id],
      });
      await queryClient.invalidateQueries({ queryKey: ["notifications"] });
      await queryClient.invalidateQueries({
        queryKey: ["overview-status-counts"],
      });
    },
    onError: (err: unknown) => {
      const message =
        err instanceof Error ? err.message : "Failed to replay notification.";
      showToast("error", message);
    },
  });

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex items-center justify-between gap-4">
          <Link
            href="/notifications"
            className="text-sm font-medium text-slate-600 hover:text-slate-900"
          >
            &larr; Back to notifications
          </Link>
        </div>

        {isError ? <ErrorBanner error={error} onRetry={() => refetch()} /> : null}

        {isLoading && !data ? (
          <LoadingState label="Loading notification details..." />
        ) : data ? (
          <>
            <div className="rounded-lg border border-slate-200 bg-white p-6 shadow-xs">
              <div className="flex flex-wrap items-start justify-between gap-4">
                <div>
                  <div className="flex items-center gap-3">
                    <h1 className="text-xl font-bold text-slate-900">
                      Notification
                    </h1>
                    <StatusBadge status={data.notification.status} />
                  </div>
                  <p className="mt-1 font-mono text-xs text-slate-500">
                    {data.notification.id}
                  </p>
                </div>

                <ReplayButton
                  status={data.notification.status}
                  isPending={replayMutation.isPending}
                  onConfirmReplay={async () => {
                    await replayMutation.mutateAsync();
                  }}
                />
              </div>

              <dl className="mt-6 grid grid-cols-1 gap-4 border-t border-slate-200 pt-4 text-sm sm:grid-cols-2 lg:grid-cols-3">
                <div>
                  <dt className="text-xs font-medium text-slate-500">Channel</dt>
                  <dd className="mt-1 font-medium text-slate-900">
                    {data.notification.channel}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-slate-500">
                    Recipient
                  </dt>
                  <dd className="mt-1 font-mono text-xs text-slate-900">
                    {data.notification.recipient}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-slate-500">
                    Attempt Count
                  </dt>
                  <dd className="mt-1 font-medium text-slate-900">
                    {data.notification.attemptCount}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-slate-500">
                    Template ID
                  </dt>
                  <dd className="mt-1 font-mono text-xs text-slate-900">
                    {data.notification.templateId ?? "—"}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-slate-500">
                    Created At
                  </dt>
                  <dd className="mt-1 text-slate-900">
                    {new Date(data.notification.createdAt).toLocaleString()}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-slate-500">
                    Updated At
                  </dt>
                  <dd className="mt-1 text-slate-900">
                    {new Date(data.notification.updatedAt).toLocaleString()}
                  </dd>
                </div>
              </dl>
            </div>

            <div className="space-y-3">
              <h2 className="text-lg font-semibold text-slate-900">
                Delivery Attempts
              </h2>
              <AttemptTimeline attempts={data.attempts} />
            </div>
          </>
        ) : null}
      </div>
    </AppShell>
  );
}
