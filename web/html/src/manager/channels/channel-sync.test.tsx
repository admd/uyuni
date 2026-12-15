/*
 * SPDX-FileCopyrightText: 2026 SUSE LLC
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */

import { rest } from "msw";

import { click, render, screen, server, type, waitFor } from "utils/test-utils";

import { ChannelSync } from "./channel-sync";

const URL = "/rhn/manager/api/channels/42/sync";

const settings = {
  autoSync: true,
  filters: "+zsh*",
  hasRepositories: true,
  status: "FINISHED",
  lastSynced: "2026-12-01T10:00:00.000Z",
  canEdit: true,
};

const reply = (data: object) => rest.get(URL, (req, res, ctx) => res(ctx.json({ success: true, messages: [], data })));

const filtersField = () => screen.getByRole("textbox") as HTMLInputElement;

describe("ChannelSync", () => {
  beforeAll(() => {
    window.csrfToken = "test-token";
  });

  test("shows the settings of the channel", async () => {
    server.use(reply(settings));

    render(<ChannelSync channelId="42" />);

    expect(await screen.findByText("Auto-sync is enabled for this channel")).toBeTruthy();
    expect(filtersField().value).toBe("+zsh*");
    expect(screen.getByText("Synced")).toBeTruthy();
  });

  test("saves the changed settings", async () => {
    let body: any;
    server.use(
      reply(settings),
      rest.post(URL, (req, res, ctx) => {
        body = req.body;
        return res(ctx.json({ success: true, messages: [], data: { ...settings, ...body } }));
      })
    );
    render(<ChannelSync channelId="42" />);
    await screen.findByText("Auto-sync is enabled for this channel");

    await click(screen.getByText("Auto-sync is enabled for this channel"));
    await type(filtersField(), "+zsh*,kernel*");
    await click(screen.getByText("Save"));

    expect(await screen.findByText("The settings were saved.")).toBeTruthy();
    expect(body).toEqual({ autoSync: false, filters: "+zsh*,kernel*", syncNow: false });
    expect(screen.getByText("Auto-sync is disabled for this channel")).toBeTruthy();
  });

  test("Save & Sync Now asks for a synchronization", async () => {
    let body: any;
    server.use(
      reply(settings),
      rest.post(URL, (req, res, ctx) => {
        body = req.body;
        return res(ctx.json({ success: true, messages: [], data: { ...settings, status: "IN_PROGRESS" } }));
      })
    );
    render(<ChannelSync channelId="42" />);
    await screen.findByText("Save & Sync Now");

    await click(screen.getByText("Save & Sync Now"));

    expect(await screen.findByText("Syncing")).toBeTruthy();
    expect(body.syncNow).toBe(true);
  });

  test("Cancel restores the loaded values", async () => {
    server.use(reply(settings));
    render(<ChannelSync channelId="42" />);
    await screen.findByText("Auto-sync is enabled for this channel");
    await type(filtersField(), "-debug*");

    await click(screen.getByText("Cancel"));

    expect(filtersField().value).toBe("+zsh*");
  });

  test("shows the error of the server and keeps the typed filters", async () => {
    server.use(
      reply(settings),
      rest.post(URL, (req, res, ctx) =>
        res(ctx.status(400), ctx.json({ success: false, messages: ["Filters must start with + or -"] }))
      )
    );
    render(<ChannelSync channelId="42" />);
    await screen.findByText("Auto-sync is enabled for this channel");
    await type(filtersField(), "zsh*");

    await click(screen.getByText("Save"));

    expect(await screen.findByText("Filters must start with + or -")).toBeTruthy();
    expect(filtersField().value).toBe("zsh*");
  });

  test("disables the buttons while saving", async () => {
    server.use(
      reply(settings),
      rest.post(URL, (req, res, ctx) => res(ctx.delay(300), ctx.json({ success: true, messages: [], data: settings })))
    );
    render(<ChannelSync channelId="42" />);
    await screen.findByText("Auto-sync is enabled for this channel");
    await type(filtersField(), "-debug*");

    await click(screen.getByText("Save"));

    expect((screen.getByText("Save & Sync Now").closest("button") as HTMLButtonElement).disabled).toBe(true);
    await waitFor(() => expect(screen.getByText("The settings were saved.")).toBeTruthy());
  });

  test("does not offer to change what the user may not edit", async () => {
    server.use(reply({ ...settings, canEdit: false }));

    render(<ChannelSync channelId="42" />);

    await screen.findByText("Auto-sync is enabled for this channel");
    expect(filtersField().disabled).toBe(true);
    expect((screen.getByText("Save & Sync Now").closest("button") as HTMLButtonElement).disabled).toBe(true);
  });

  test("hides the status of channels without repositories", async () => {
    server.use(reply({ ...settings, hasRepositories: false, status: undefined }));

    render(<ChannelSync channelId="42" />);

    await screen.findByText("Auto-sync is enabled for this channel");
    expect(screen.queryByText("Synchronization status")).toBeNull();
    expect(screen.queryByText("Save & Sync Now")).toBeNull();
  });
});
