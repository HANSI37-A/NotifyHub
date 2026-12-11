import { z } from "zod";
import {
  ApiErrorBodySchema,
  NotificationDetail,
  NotificationDetailSchema,
  NotificationPage,
  NotificationPageSchema,
  NotificationSchema,
  NotificationStatus,
  Template,
  TemplateListSchema,
  WebhookEndpoint,
  WebhookEndpointListSchema,
} from "./schemas";

export class ApiClientError extends Error {
  readonly status: number;
  readonly code: string;
  readonly retryAfterSeconds: number | null;

  constructor(
    message: string,
    status: number,
    code = "API_ERROR",
    retryAfterSeconds: number | null = null
  ) {
    super(message);
    this.name = "ApiClientError";
    this.status = status;
    this.code = code;
    this.retryAfterSeconds = retryAfterSeconds;
  }
}

async function fetchAndValidate<T>(
  url: string,
  schema: z.ZodType<T>,
  init?: RequestInit
): Promise<T> {
  const response = await fetch(url, {
    ...init,
    headers: {
      Accept: "application/json",
      ...init?.headers,
    },
  });

  if (response.status === 401) {
    if (typeof window !== "undefined" && window.location.pathname !== "/login") {
      window.location.assign("/login");
    }
    throw new ApiClientError("Session expired. Please sign in again.", 401, "UNAUTHORIZED");
  }

  if (response.status === 429) {
    const rawRetry = response.headers.get("Retry-After");
    const parsedSeconds = rawRetry ? Number.parseInt(rawRetry, 10) : 5;
    const seconds = Number.isFinite(parsedSeconds) && parsedSeconds > 0 ? parsedSeconds : 5;
    throw new ApiClientError(
      `Slow down, retry in ${seconds} seconds.`,
      429,
      "RATE_LIMITED",
      seconds
    );
  }

  const text = await response.text();
  let json: unknown = null;
  if (text) {
    try {
      json = JSON.parse(text);
    } catch {
      throw new ApiClientError(
        `Unexpected response from server (HTTP ${response.status})`,
        response.status
      );
    }
  }

  if (!response.ok) {
    const parsedError = ApiErrorBodySchema.safeParse(json);
    const message =
      parsedError.success && parsedError.data.message
        ? parsedError.data.message
        : `Request failed (HTTP ${response.status})`;
    const code =
      parsedError.success && parsedError.data.code
        ? parsedError.data.code
        : "API_ERROR";
    throw new ApiClientError(message, response.status, code);
  }

  const validated = schema.safeParse(json);
  if (!validated.success) {
    throw new ApiClientError(
      "Received invalid data shape from API",
      500,
      "VALIDATION_ERROR"
    );
  }
  return validated.data;
}

export async function fetchStatusCount(status: NotificationStatus): Promise<number> {
  const page = await fetchAndValidate(
    `/api/notifications?status=${encodeURIComponent(status)}&size=1`,
    NotificationPageSchema
  );
  return page.totalElements;
}

export async function fetchNotifications(params: {
  status?: string;
  channel?: string;
  page?: number;
  size?: number;
}): Promise<NotificationPage> {
  const query = new URLSearchParams();
  if (params.status) query.set("status", params.status);
  if (params.channel) query.set("channel", params.channel);
  query.set("page", String(params.page ?? 0));
  query.set("size", String(params.size ?? 20));
  return fetchAndValidate(`/api/notifications?${query.toString()}`, NotificationPageSchema);
}

export async function fetchNotificationDetail(id: string): Promise<NotificationDetail> {
  return fetchAndValidate(
    `/api/notifications/${encodeURIComponent(id)}`,
    NotificationDetailSchema
  );
}

export async function replayNotification(id: string) {
  return fetchAndValidate(
    `/api/notifications/${encodeURIComponent(id)}/retry`,
    NotificationSchema,
    { method: "POST" }
  );
}

export async function fetchTemplates(): Promise<Template[]> {
  return fetchAndValidate("/api/templates", TemplateListSchema);
}

export async function fetchWebhooks(): Promise<WebhookEndpoint[]> {
  return fetchAndValidate("/api/webhooks", WebhookEndpointListSchema);
}
