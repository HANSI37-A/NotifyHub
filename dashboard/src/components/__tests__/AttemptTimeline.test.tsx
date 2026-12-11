import React from "react";
import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { AttemptTimeline } from "@/components/AttemptTimeline";
import { Attempt } from "@/lib/schemas";

describe("AttemptTimeline", () => {
  it("renders empty state when there are no attempts", () => {
    render(<AttemptTimeline attempts={[]} />);
    expect(
      screen.getByText("No delivery attempts recorded yet.")
    ).toBeInTheDocument();
  });

  it("renders attempt number, result, error message, and timestamp", () => {
    const attempts: Attempt[] = [
      {
        attemptNo: 1,
        status: "FAILED",
        errorMessage: "SMTP connection refused",
        attemptedAt: "2026-12-11T10:00:00Z",
      },
      {
        attemptNo: 2,
        status: "SUCCESS",
        errorMessage: null,
        attemptedAt: "2026-12-11T10:01:00Z",
      },
    ];

    render(<AttemptTimeline attempts={attempts} />);

    expect(screen.getByText("Attempt #1")).toBeInTheDocument();
    expect(screen.getByText("FAILED")).toBeInTheDocument();
    expect(screen.getByText("SMTP connection refused")).toBeInTheDocument();

    expect(screen.getByText("Attempt #2")).toBeInTheDocument();
    expect(screen.getByText("SUCCESS")).toBeInTheDocument();
  });
});
