import { z } from "zod";

export const NotificationStatusSchema = z.enum([
  "QUEUED",
  "PROCESSING",
  "RETRYING",
  "SENT",
  "FAILED",
]);
export type NotificationStatus = z.infer<typeof NotificationStatusSchema>;

export const ChannelSchema = z.enum(["EMAIL", "WEBHOOK"]);
export type Channel = z.infer<typeof ChannelSchema>;

export const NotificationSchema = z.object({
  id: z.string(),
  channel: ChannelSchema,
  recipient: z.string(),
  templateId: z.string().nullable(),
  status: NotificationStatusSchema,
  attemptCount: z.number().int(),
  createdAt: z.string(),
  updatedAt: z.string(),
});
export type Notification = z.infer<typeof NotificationSchema>;

export const NotificationPageSchema = z.object({
  items: z.array(NotificationSchema),
  page: z.number().int(),
  size: z.number().int(),
  totalElements: z.number().int(),
  totalPages: z.number().int(),
});
export type NotificationPage = z.infer<typeof NotificationPageSchema>;

export const AttemptSchema = z.object({
  attemptNo: z.number().int(),
  status: z.enum(["SUCCESS", "FAILED"]),
  errorMessage: z.string().nullable(),
  attemptedAt: z.string(),
});
export type Attempt = z.infer<typeof AttemptSchema>;

export const NotificationDetailSchema = z.object({
  notification: NotificationSchema,
  attempts: z.array(AttemptSchema),
});
export type NotificationDetail = z.infer<typeof NotificationDetailSchema>;

export const TemplateSchema = z.object({
  id: z.string(),
  name: z.string(),
  channel: ChannelSchema,
  subject: z.string().nullable(),
  body: z.string(),
  createdAt: z.string(),
});
export type Template = z.infer<typeof TemplateSchema>;

export const TemplateListSchema = z.array(TemplateSchema);

export const WebhookEndpointSchema = z.object({
  id: z.string(),
  url: z.string(),
  active: z.boolean(),
});
export type WebhookEndpoint = z.infer<typeof WebhookEndpointSchema>;

export const WebhookEndpointListSchema = z.array(WebhookEndpointSchema);

export const ApiErrorBodySchema = z.object({
  code: z.string().optional(),
  message: z.string().optional(),
  details: z.unknown().optional(),
  timestamp: z.string().optional(),
  path: z.string().optional(),
});
