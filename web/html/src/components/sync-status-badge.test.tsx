/*
 * SPDX-FileCopyrightText: 2026 SUSE LLC
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */

import { render, screen } from "utils/test-utils";

import { SyncStatusBadge } from "./sync-status-badge";

describe("SyncStatusBadge", () => {
  test.each([
    ["NOT_SYNCED", "Not synced yet", "label-default"],
    ["IN_PROGRESS", "Syncing", "label-info"],
    ["FINISHED", "Synced", "label-success"],
    ["FAILED", "Sync failed", "label-danger"],
  ] as const)("renders %s", (status, text, className) => {
    render(<SyncStatusBadge status={status} />);

    expect(screen.getByText(text).className).toBe("label " + className);
  });

  test("renders nothing without a status", () => {
    const { container } = render(<SyncStatusBadge status={null} />);

    expect(container.firstChild).toBeNull();
  });
});
