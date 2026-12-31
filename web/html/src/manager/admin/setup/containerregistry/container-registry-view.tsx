/*
 * SPDX-FileCopyrightText: 2026 SUSE LLC
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */

import { Component } from "react";

import SpaRenderer from "core/spa/spa-renderer";

import { AsyncButton, Button, LinkButton } from "components/buttons";
import { FromNow } from "components/datetime/FromNow";
import { DeleteDialog } from "components/dialog/DeleteDialog";
import { ModalButton } from "components/dialog/ModalButton";
import { Check } from "components/input/check/Check";
import { Messages } from "components/messages/messages";
import { TopPanel } from "components/panels/TopPanel";
import { SectionToolbar } from "components/section-toolbar/section-toolbar";
import { Column } from "components/table/Column";
import { Table } from "components/table/Table";

import { localizedMoment } from "utils/datetime";
import { Utils } from "utils/functions";
import Network from "utils/network";

import { SetupHeader } from "../setup-header";
import { ContainerImageForm, ContainerImageFormModel, emptyContainerImageFormModel } from "./container-image-form";

// Set by view.jade
declare global {
  interface Window {
    registryId?: string;
  }
}

const messageMap = {
  repository_tag_arch_required: t("Repository, tag and at least one architecture are required."),
  image_exists: t("This repository is already mirrored."),
  not_found: t("Not found."),
};

/** How often to check whether a scheduled synchronization has finished. */
const POLL_INTERVAL_MS = 5000;

/** Give up waiting for a synchronization after this long. */
const SYNC_TIMEOUT_MS = 3 * 60 * 1000;

type ContainerImage = {
  id: number;
  repository: string;
  arches?: string[];
  tag: string;
  tags?: { tag: string; arch: string }[];
  trackLatest: boolean;
  tagPattern?: string | null;
  keepPreviousCount?: number | null;
  autoSync: boolean;
  lastSyncDate: number | null;
  lastSyncStatus?: string | null;
  errorMessage?: string | null;
  sizeBytes?: number | null;
  digest?: string | null;
};

/** Sync reached the image once lastSyncDate moved past the baseline. */
const hasSyncConcluded = (image: ContainerImage, baseline: number | null): boolean =>
  !!image.lastSyncDate && (baseline === null || image.lastSyncDate > baseline);

/** Order by a possibly missing number, keeping rows without a value last in both directions. */
const compareNullable =
  (columnKey: "lastSyncDate" | "sizeBytes") =>
  (first: ContainerImage, second: ContainerImage, _key: string, direction: number) => {
    const lhs = first[columnKey];
    const rhs = second[columnKey];
    const lhsMissing = lhs === null || lhs === undefined;
    const rhsMissing = rhs === null || rhs === undefined;
    if (lhsMissing || rhsMissing) {
      return lhsMissing === rhsMissing ? 0 : lhsMissing ? 1 : -1;
    }
    return (lhs - rhs) * direction;
  };

const formatSize = (bytes?: number | null) => {
  if (!bytes) {
    return "";
  }
  const units = ["B", "KiB", "MiB", "GiB"];
  let value = bytes;
  let unit = 0;
  while (value >= 1024 && unit < units.length - 1) {
    value /= 1024;
    unit += 1;
  }
  return unit === 0 ? `${value} ${units[unit]}` : `${value.toFixed(2)} ${units[unit]}`;
};

type Props = Record<never, never>;

type State = {
  registry?: { id: number; label: string };
  images: ContainerImage[];
  addFormKey: number;
  messages: React.ReactNode;
  selectedImage?: ContainerImage;
  selectedItems: number[];
  showAddForm: boolean;
  /** Images being synchronized, mapped to their lastSyncDate when the sync was requested. */
  syncingSince: Record<number, number | null>;
};

class ContainerRegistryView extends Component<Props, State> {
  private pollTimer: number | null = null;

  constructor(props: Props) {
    super(props);
    this.state = {
      images: [],
      addFormKey: 0,
      messages: [],
      selectedItems: [],
      showAddForm: false,
      syncingSince: {},
    };
  }

  componentWillUnmount() {
    this.stopPolling();
  }

  componentDidMount() {
    this.reloadRegistry();
    this.reloadImages();
  }

  reloadRegistry = () => {
    return Network.get("/rhn/manager/api/admin/containerregistry/" + window.registryId).then((res) => {
      if (res.success) {
        this.setState({ registry: res.data });
      } else {
        window.location.href = "/rhn/manager/admin/setup/containerregistry";
      }
    });
  };

  reloadImages = () => {
    return Network.get("/rhn/manager/api/admin/containerregistry/" + window.registryId + "/images").then((data) => {
      this.setState({ images: data });
    });
  };

  showErrors = (data: { messages: string[] }) => {
    this.setState({
      messages: (
        <Messages
          items={data.messages.map((msg) => {
            return { severity: "error", text: messageMap[msg] || msg };
          })}
        />
      ),
    });
  };

  showSuccess = (text: string) => {
    this.setState({
      messages: <Messages items={[{ severity: "success", text: text }]} />,
    });
  };

  toggleAutoSync = (row: ContainerImage, enabled: boolean) => {
    return Network.post(
      "/rhn/manager/api/admin/containerregistry/" + window.registryId + "/images/auto-sync/" + row.id,
      // A bare boolean would be sent as an empty body.
      { autoSync: enabled }
    ).then((data) => {
      if (!data.success) {
        this.showErrors(data);
      }
      this.reloadImages();
    });
  };

  addImage = (model: ContainerImageFormModel) => {
    const payload = {
      ...model,
      // An empty count means the global default, which the server expects as null.
      keepPreviousCount: model.keepPreviousCount === "" ? null : Number(model.keepPreviousCount),
    };
    return Network.post("/rhn/manager/api/admin/containerregistry/" + window.registryId + "/images/add", payload).then(
      (data) => {
        if (data.success) {
          this.setState((prevState) => ({
            addFormKey: prevState.addFormKey + 1,
            selectedItems: [...prevState.selectedItems, data.data.id],
          }));
          this.showSuccess(t("Container image added."));
          this.reloadImages();
        } else {
          this.showErrors(data);
        }
      }
    );
  };

  removeImage = (image: ContainerImage) => {
    return Network.post("/rhn/manager/api/admin/containerregistry/" + window.registryId + "/images/remove", image).then(
      (data) => {
        if (data.success) {
          this.showSuccess(t("Container image removed."));
          this.reloadImages();
        } else {
          this.showErrors(data);
        }
      }
    );
  };

  handleSelectItems = (items: number[]) => {
    this.setState({ selectedItems: items });
  };

  clearSelection = () => {
    this.setState({ selectedItems: [] });
  };

  toggleAddForm = () => {
    this.setState((prevState) => ({ showAddForm: !prevState.showAddForm }));
  };

  syncIds = (ids: number[]) => {
    // Drop the previous run's result.
    this.clearMessages();

    // Polling compares against these to detect when the job reached the images.
    const baseline = {};
    ids.forEach((id) => {
      const image = this.state.images.find((candidate) => candidate.id === id);
      baseline[id] = image?.lastSyncDate ?? null;
    });

    return Network.post("/rhn/manager/api/admin/containerregistry/" + window.registryId + "/images/sync", ids).then(
      (data) => {
        if (data.success) {
          this.showSuccess(t("Synchronization has been scheduled."));
          this.setState((prevState) => ({ syncingSince: { ...prevState.syncingSince, ...baseline } }));
          return this.reloadImages().then(() => {
            this.startPolling(ids);
          });
        }
        this.showErrors(data);
        return undefined;
      }
    );
  };

  startPolling = (ids: number[]) => {
    this.stopPolling();
    const startedAt = Date.now();
    this.pollTimer = window.setInterval(() => {
      if (Date.now() - startedAt > SYNC_TIMEOUT_MS) {
        this.stopPolling();
        this.setState({ syncingSince: {} });
        this.showErrors({
          messages: [
            t(
              "The synchronization did not finish within three minutes. It may still be running; check the task engine status for details."
            ),
          ],
        });
        return;
      }

      this.reloadImages().then(() => {
        const { syncingSince, images } = this.state;
        // A request in flight when polling stopped must not report an outcome.
        if (Object.keys(syncingSince).length === 0) {
          this.stopPolling();
          return;
        }

        const remaining = Object.entries(syncingSince).filter(([id, since]) => {
          const image = images.find((candidate) => candidate.id === Number(id));
          return image !== undefined && !hasSyncConcluded(image, since);
        });

        if (remaining.length === 0) {
          this.stopPolling();
          this.setState({ syncingSince: {} });
          this.reportSyncOutcome(ids);
        } else if (remaining.length < Object.keys(syncingSince).length) {
          this.setState({ syncingSince: Object.fromEntries(remaining) });
        }
      });
    }, POLL_INTERVAL_MS);
  };

  stopPolling = () => {
    if (this.pollTimer !== null) {
      window.clearInterval(this.pollTimer);
      this.pollTimer = null;
    }
  };

  /** Report the outcome of the images this synchronization covered only. */
  reportSyncOutcome = (ids: number[]) => {
    const failed = this.state.images.filter((image) => ids.includes(image.id) && image.lastSyncStatus === "failed");
    if (failed.length === 0) {
      this.showSuccess(t("Synchronization finished."));
      return;
    }
    this.showErrors({
      messages: failed.map(
        (image) => `${image.repository} (${(image.arches ?? []).join(", ")}): ${image.errorMessage}`
      ),
    });
  };

  clearMessages = () => {
    this.setState({ messages: [] });
  };

  isSyncing = (row: ContainerImage) => Object.prototype.hasOwnProperty.call(this.state.syncingSince, row.id);

  syncSelected = () => {
    return this.syncIds(this.state.selectedItems).then(() => {
      this.setState({ selectedItems: [] });
    });
  };

  selectImage = (row?: ContainerImage) => {
    this.setState({ selectedImage: row });
  };

  /** Last sync result: the status icon plus the date. */
  renderLastSync = (row: ContainerImage) => {
    if (this.isSyncing(row)) {
      return (
        <span className="text-muted" title={t("Synchronization in progress")}>
          <i className="fa fa-spinner fa-spin me-1" />
          {t("syncing…")}
        </span>
      );
    }

    if (!row.lastSyncDate) {
      return <span className="text-muted">{t("never")}</span>;
    }

    const icon =
      row.lastSyncStatus === "success" ? (
        <i className="fa fa-check-circle text-success" title={t("Last synchronization succeeded")} />
      ) : row.lastSyncStatus === "failed" ? (
        <i
          className="fa fa-times-circle-o text-danger"
          data-bs-toggle="tooltip"
          title={row.errorMessage || t("Last synchronization failed")}
        />
      ) : (
        <i className="fa fa-minus-circle text-muted" title={t("No synchronization recorded")} />
      );

    return (
      <span className="d-inline-flex align-items-center gap-1">
        {icon}
        <FromNow value={localizedMoment(row.lastSyncDate)} />
      </span>
    );
  };

  /** The newest tag as a badge, with older retained tags below, grouped per tag across architectures. */
  renderTags = (row: ContainerImage) => {
    const byTag = new Map();
    (row.tags || []).forEach((entry) => {
      const group = byTag.get(entry.tag) ?? { tag: entry.tag, arches: [] };
      group.arches.push(entry.arch);
      byTag.set(entry.tag, group);
    });

    const selected = row.arches ?? [];
    const missing = (arches) => selected.filter((arch) => !arches.includes(arch));
    const showMissing = row.lastSyncStatus === "success" && byTag.size > 0;

    const badge = (tag, arches, className) => {
      const absent = showMissing ? missing(arches) : [];
      return (
        <span key={tag} className={className}>
          {tag}
          {absent.length > 0 && (
            <i
              className="fa fa-exclamation-triangle ms-1"
              title={t("Upstream does not publish this tag for {arches}.", { arches: absent.join(", ") })}
            />
          )}
        </span>
      );
    };

    const newest = byTag.get(row.tag);
    const older = [...byTag.values()]
      .filter((group) => group.tag !== row.tag)
      .sort((first, second) => second.tag.localeCompare(first.tag, undefined, { numeric: true }));

    return (
      <>
        {badge(row.tag, newest ? newest.arches : [], "label label-info")}
        {older.length > 0 && (
          <div className="mt-1">{older.map((group) => badge(group.tag, group.arches, "label label-default ms-1"))}</div>
        )}
      </>
    );
  };

  /** Pinned or tracking icon with a tooltip. */
  renderMode = (row: ContainerImage) => {
    if (!row.trackLatest) {
      return (
        <i
          className="fa fa-thumb-tack text-muted"
          data-bs-toggle="tooltip"
          title={t("Pinned to {tag}: it stays on this tag and is never advanced.", { tag: row.tag })}
        />
      );
    }
    const retention =
      row.keepPreviousCount === null || row.keepPreviousCount === undefined
        ? t("Keeping the default number of previous tags.")
        : t("Keeping {count} previous tag(s).", { count: row.keepPreviousCount });
    return (
      <i
        className="fa fa-arrow-up text-success"
        data-bs-toggle="tooltip"
        title={[
          t("Tracks newer releases matching {pattern}", {
            pattern: row.tagPattern || t("the tag's series"),
          }),
          retention,
        ].join(" ")}
      />
    );
  };

  /** Short digest; the full value is the tooltip. */
  renderDigest = (row: ContainerImage) => {
    if (!row.digest) {
      return "";
    }
    const short = row.digest.replace(/^sha256:/, "").slice(0, 12);
    return (
      <code title={row.digest} className="small">
        {short}
      </code>
    );
  };

  render() {
    const { registry } = this.state;
    if (!registry) {
      return null;
    }

    return (
      <>
        <SetupHeader />
        <TopPanel
          title={t("Container Registry: {label}", { label: registry.label })}
          icon="fa fa-list"
          button={
            <div className="pull-right btn-group">
              <LinkButton
                href="/rhn/manager/admin/setup/containerregistry"
                className="btn-default"
                icon="fa-chevron-left"
                text={t("Back to List")}
              />
              <LinkButton
                href={`/rhn/manager/admin/setup/containerregistry/edit/${registry.id}`}
                className="btn-default"
                icon="fa-edit"
                text={t("Edit")}
              />
            </div>
          }
        >
          {this.state.messages}

          <h3>{t("Container Images")}</h3>
          <SectionToolbar>
            <div className="action-button-wrapper d-flex justify-content-between">
              <div className="btn-group">
                <Button
                  id="clear-selection"
                  icon="fa-eraser"
                  className="btn-default"
                  title={t("Clear container images selection")}
                  text={t("Clear")}
                  handler={this.clearSelection}
                  disabled={this.state.selectedItems.length === 0}
                />
                <AsyncButton
                  id="sync-selected"
                  icon="fa-refresh"
                  className="btn-primary"
                  text={
                    t("Sync Container Images") +
                    (this.state.selectedItems.length > 0 ? ` (${this.state.selectedItems.length})` : "")
                  }
                  disabled={this.state.selectedItems.length === 0}
                  action={this.syncSelected}
                />
              </div>
              <div className="btn-group">
                <Button
                  id="toggle-add-image"
                  icon={this.state.showAddForm ? "fa-times" : "fa-plus"}
                  className="btn-default"
                  title={t("Add Container Image")}
                  text={this.state.showAddForm ? t("Cancel") : t("Add Container Image")}
                  handler={this.toggleAddForm}
                />
              </div>
            </div>
          </SectionToolbar>
          <Table
            data={this.state.images}
            identifier={(row) => row.id}
            initialSortColumnKey="repository"
            selectable
            selectedItems={this.state.selectedItems}
            onSelect={this.handleSelectItems}
          >
            <Column
              columnKey="repository"
              width="32%"
              comparator={Utils.sortByText}
              header={t("Repository")}
              cell={(row) => row.repository}
            />
            <Column
              columnKey="arches"
              comparator={Utils.sortByText}
              header={t("Architectures")}
              cell={(row) =>
                (row.arches ?? []).map((arch) => (
                  <span key={arch} className="label label-default me-1">
                    {arch}
                  </span>
                ))
              }
            />
            <Column
              columnKey="tag"
              width="10%"
              comparator={Utils.sortByText}
              header={t("Tags")}
              cell={this.renderTags}
            />
            <Column
              columnKey="mode"
              width="1%"
              headerClass="text-center"
              columnClass="text-center"
              header={t("Mode")}
              cell={this.renderMode}
            />
            <Column
              columnKey="autoSync"
              width="1%"
              headerClass="text-center"
              columnClass="text-center"
              header={t("Automatic sync")}
              cell={(row) => (
                <Check
                  checked={row.autoSync}
                  onChange={(checked) => this.toggleAutoSync(row, checked)}
                  title={t("Include this image in the nightly synchronization")}
                />
              )}
            />
            <Column
              columnKey="lastSyncDate"
              comparator={compareNullable("lastSyncDate")}
              header={t("Last sync")}
              cell={this.renderLastSync}
            />
            <Column
              columnKey="sizeBytes"
              comparator={compareNullable("sizeBytes")}
              header={t("Size")}
              cell={(row) => formatSize(row.sizeBytes)}
            />
            <Column columnKey="digest" header={t("Digest")} cell={this.renderDigest} />
            <Column
              columnKey="actions"
              columnClass="text-right"
              headerClass="text-right"
              header={t("Actions")}
              cell={(row) => (
                <div className="pull-right btn-group">
                  <AsyncButton
                    className="btn-default btn-sm"
                    title={t("Sync now")}
                    icon="fa-refresh"
                    action={() => this.syncIds([row.id])}
                  />
                  <ModalButton
                    className="btn-default btn-sm"
                    title={t("Remove")}
                    icon="fa-trash"
                    target="remove-image-modal"
                    item={row}
                    onClick={this.selectImage}
                  />
                </div>
              )}
            />
          </Table>

          {this.state.showAddForm && (
            <>
              <h4>{t("Add Container Image")}</h4>
              <ContainerImageForm
                key={this.state.addFormKey}
                initialValues={emptyContainerImageFormModel()}
                onSubmit={this.addImage}
              />
            </>
          )}
        </TopPanel>
        <DeleteDialog
          id="remove-image-modal"
          title={t("Remove Container Image")}
          content={
            <span>
              {t("Are you sure you want to stop mirroring")}{" "}
              <strong>
                {this.state.selectedImage
                  ? `${this.state.selectedImage.repository}:${this.state.selectedImage.tag} (${(
                      this.state.selectedImage.arches ?? []
                    ).join(", ")})`
                  : ""}
              </strong>
              ?
            </span>
          }
          item={this.state.selectedImage}
          onConfirm={(item) => this.removeImage(item)}
          onClosePopUp={() => this.selectImage(undefined)}
        />
      </>
    );
  }
}

export const renderer = () =>
  SpaRenderer.renderNavigationReact(<ContainerRegistryView />, document.getElementById("container-registry-view"));
