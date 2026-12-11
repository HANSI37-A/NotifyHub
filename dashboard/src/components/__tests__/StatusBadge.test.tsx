import React from "react";
import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { StatusBadge } from "@/components/StatusBadge";
import { NotificationStatus } from "@/lib/schemas";

describe("StatusBadge", () => {
  it.each<[NotificationStatus, string]>([
    ["QUEUED", "bg-slate-100"],
    ["PROCESSING", "bg-blue-100"],
    ["RETRYING", "bg-amber-100"],
    ["SENT", "bg-emerald-100"],
    ["FAILED", "bg-red-100"],
  ])("renders %s with expected color styling", (status, expectedClass) => {
    render(<StatusBadge status={status} />);
    const badge = screen.getByText(status);
    expect(badge).toBeInTheDocument();
    expect(badge).toHaveClass(expectedClass);
  });
});
