/*
 * SPDX-FileCopyrightText: 2026 SUSE LLC
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */

import { useCallback, useEffect, useState } from "react";

import SpaRenderer from "core/spa/spa-renderer";

import { Button } from "components/buttons";
import { Form } from "components/input/form/Form";
import { Text } from "components/input/text/Text";
import { Messages, MessageType, Utils as MessagesUtils } from "components/messages/messages";
import { type SyncStage, SyncStatusBadge } from "components/sync-status-badge";
import { Toggler } from "components/toggler";

import Network from "utils/network";

const POLL_INTERVAL_MS = 5000;
// how many times to look for a synchronization that was just requested, before giving up
const POLLS_TO_SEE_SYNC_START = 6;

type SyncSettings = {
  autoSync: boolean;
  filters: string;
  hasRepositories: boolean;
  status?: SyncStage;
  lastSynced?: string;
  canEdit: boolean;
};

type FormModel = {
  filters: string;
};

type Props = {
  channelId: string;
};

const settingsUrl = (channelId: string) => `/rhn/manager/api/channels/${channelId}/sync`;

export const ChannelSync = ({ channelId }: Props) => {
  const [settings, setSettings] = useState<SyncSettings | null>(null);
  const [autoSync, setAutoSync] = useState(true);
  const [model, setModel] = useState<FormModel>({ filters: "" });
  const [messages, setMessages] = useState<MessageType[]>([]);
  const [saving, setSaving] = useState(false);
  const [pollsLeft, setPollsLeft] = useState(0);

  const show = useCallback((loaded: SyncSettings) => {
    setSettings(loaded);
    setAutoSync(loaded.autoSync);
    setModel({ filters: loaded.filters });
  }, []);

  useEffect(() => {
    Network.get(settingsUrl(channelId))
      .then((response) => show(Network.unwrap(response) as SyncSettings))
      .catch((error) => setMessages(Network.responseErrorMessage(error)));
  }, [channelId, show]);

  // While a synchronization runs, or was just requested, keep the status up to date. Each answer replaces
  // the settings, which schedules the next poll.
  const isSyncing = settings?.status === "IN_PROGRESS";
  useEffect(() => {
    if (!isSyncing && pollsLeft <= 0) {
      return;
    }
    const timer = setTimeout(() => {
      Network.get(settingsUrl(channelId))
        .then((response) => {
          const loaded = Network.unwrap(response) as SyncSettings;
          // only the status changes by itself, the user may be editing the rest
          setSettings((previous) =>
            previous ? { ...previous, status: loaded.status, lastSynced: loaded.lastSynced } : loaded
          );
          setPollsLeft((left) => (loaded.status === "IN_PROGRESS" ? 0 : Math.max(left - 1, 0)));
        })
        .catch(() => setPollsLeft(0));
    }, POLL_INTERVAL_MS);
    return () => clearTimeout(timer);
  }, [channelId, isSyncing, pollsLeft, settings]);

  const save = (syncNow: boolean) => {
    setSaving(true);
    setMessages([]);
    Network.post(settingsUrl(channelId), { autoSync, filters: model.filters, syncNow })
      .then((response) => {
        show(Network.unwrap(response) as SyncSettings);
        setMessages(
          MessagesUtils.success(
            syncNow ? t("The settings were saved and a synchronization was scheduled.") : t("The settings were saved.")
          )
        );
        if (syncNow) {
          setPollsLeft(POLLS_TO_SEE_SYNC_START);
        }
      })
      .catch((error) => setMessages(Network.responseErrorMessage(error)))
      .finally(() => setSaving(false));
  };

  const cancel = () => {
    if (settings) {
      show(settings);
    }
    setMessages([]);
  };

  if (!settings) {
    return <Messages items={messages} />;
  }

  const disabled = saving || !settings.canEdit;
  const changed = autoSync !== settings.autoSync || model.filters !== settings.filters;

  return (
    <div className="channel-sync">
      <Messages items={messages} />
      <div className="form-horizontal">
        <div className="form-group">
          <label className="col-md-3 control-label">{t("Auto-sync")}</label>
          <div className="col-md-6">
            <Toggler
              value={autoSync}
              disabled={disabled}
              handler={setAutoSync}
              text={autoSync ? t("Auto-sync is enabled for this channel") : t("Auto-sync is disabled for this channel")}
            />
            <span className="help-block">
              {t("When enabled, this channel synchronizes automatically according to the configured schedule.")}
            </span>
          </div>
        </div>
        {settings.hasRepositories && (
          <div className="form-group">
            <label className="col-md-3 control-label">{t("Synchronization status")}</label>
            <div className="col-md-6">
              <p className="form-control-static">
                <SyncStatusBadge status={settings.status} />{" "}
                {settings.lastSynced && (
                  <span className="text-muted">{t("Last synchronized: {date}", { date: settings.lastSynced })}</span>
                )}
              </p>
            </div>
          </div>
        )}
      </div>
      <Form
        model={model}
        onChange={(changedModel) => setModel({ ...changedModel })}
        onSubmit={() => save(false)}
        className="form-horizontal"
      >
        <Text
          name="filters"
          label={t("Package filters")}
          labelClass="col-md-3"
          divClass="col-md-6"
          placeholder="+zsh*,kernel* -zsh-html"
          disabled={disabled}
          hint={
            t(
              "Use + to include and - to exclude packages whose name matches a keyword, for example +zsh*,kernel* -zsh-html. Several keywords are separated by commas, filters by spaces and they are evaluated in order."
            ) +
            " " +
            t(
              "When a channel has package filters, they replace the filters of its repositories. Without them, the filters of each repository apply."
            )
          }
        />
        <div className="row">
          <div className="col-md-offset-3 col-md-6">
            <Button
              id="channel-sync-save"
              className="btn-primary"
              text={t("Save")}
              disabled={disabled || !changed}
              handler={() => save(false)}
            />{" "}
            {settings.hasRepositories && (
              <Button
                id="channel-sync-save-and-sync"
                className="btn-default"
                text={t("Save & Sync Now")}
                disabled={disabled}
                handler={() => save(true)}
              />
            )}{" "}
            <Button
              id="channel-sync-cancel"
              className="btn-default"
              text={t("Cancel")}
              disabled={disabled || !changed}
              handler={cancel}
            />
          </div>
        </div>
      </Form>
    </div>
  );
};

export const renderer = (id: string, { channelId }: Props) =>
  SpaRenderer.renderNavigationReact(<ChannelSync channelId={channelId} />, document.getElementById(id));
