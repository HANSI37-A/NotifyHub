import React from "react";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { ReplayButton } from "@/components/ReplayButton";
import { NotificationStatus } from "@/lib/schemas";

describe("ReplayButton", () => {
  it.each<NotificationStatus>(["QUEUED", "PROCESSING", "RETRYING", "SENT"])(
    "is hidden when status is %s",
    (status) => {
      render(<ReplayButton status={status} onConfirmReplay={vi.fn()} />);
      expect(screen.queryByRole("button", { name: /replay/i })).toBeNull();
    }
  );

  it("is visible for FAILED status and requires confirmation before replaying", async () => {
    const user = userEvent.setup();
    const onConfirm = vi.fn().mockResolvedValue(undefined);

    render(<ReplayButton status="FAILED" onConfirmReplay={onConfirm} />);

    const replayBtn = screen.getByRole("button", { name: "Replay" });
    expect(replayBtn).toBeInTheDocument();

    await user.click(replayBtn);
    expect(onConfirm).not.toHaveBeenCalled();

    const confirmBtn = screen.getByRole("button", { name: "Confirm Replay" });
    await user.click(confirmBtn);
    expect(onConfirm).toHaveBeenCalledTimes(1);
  });
});
