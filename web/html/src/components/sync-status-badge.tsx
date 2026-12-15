/*
 * SPDX-FileCopyrightText: 2026 SUSE LLC
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */

/** The synchronization stages reported by the server for a channel. */
export type SyncStage = "NOT_MIRRORED" | "NOT_SYNCED" | "IN_PROGRESS" | "FINISHED" | "FAILED";

type Props = {
  /** The synchronization stage of the channel. Nothing is rendered when it is missing. */
  status?: SyncStage | null;
};

const getBadge = (status: SyncStage) => {
  switch (status) {
    case "NOT_MIRRORED":
      return { className: "label-default", text: t("Not added") };
    case "NOT_SYNCED":
      return { className: "label-default", text: t("Not synced yet") };
    case "IN_PROGRESS":
      return { className: "label-info", text: t("Syncing") };
    case "FINISHED":
      return { className: "label-success", text: t("Synced") };
    case "FAILED":
      return { className: "label-danger", text: t("Sync failed") };
  }
};

/**
 * A pill telling if a channel is synchronized, being synchronized or has never been.
 */
export const SyncStatusBadge = ({ status }: Props) => {
  const badge = status ? getBadge(status) : undefined;
  return badge ? <span className={"label " + badge.className}>{badge.text}</span> : null;
};
