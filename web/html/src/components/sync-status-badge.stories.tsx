/*
 * SPDX-FileCopyrightText: 2026 SUSE LLC
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */

import type { Meta, StoryObj } from "@storybook/react-webpack5";

import { ExampleRow, StripedExampleSection } from "components/example-layout";

import { SyncStatusBadge } from "./sync-status-badge";

const meta = {
  title: "Components/Feedback/SyncStatusBadge",
  component: SyncStatusBadge,
  parameters: {
    docs: {
      description: {
        component: "A pill showing the synchronization status of a channel. It renders nothing without a status.",
      },
    },
  },
  args: {
    status: "FINISHED",
  },
  argTypes: {
    status: {
      control: "select",
      options: ["NOT_MIRRORED", "NOT_SYNCED", "IN_PROGRESS", "FINISHED", "FAILED"],
      description: "The synchronization stage reported by the server.",
    },
  },
} satisfies Meta<typeof SyncStatusBadge>;

export default meta;

type Story = StoryObj<typeof meta>;

export const Playground: Story = {};

export const AllStatuses: Story = {
  render: () => (
    <StripedExampleSection>
      <ExampleRow>
        <SyncStatusBadge status="NOT_SYNCED" />
        <SyncStatusBadge status="IN_PROGRESS" />
        <SyncStatusBadge status="FINISHED" />
        <SyncStatusBadge status="FAILED" />
      </ExampleRow>
    </StripedExampleSection>
  ),
  parameters: {
    controls: { disable: true },
    docs: { description: { story: "Every status a channel can have." } },
  },
};
