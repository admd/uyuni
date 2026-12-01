/*
 * SPDX-FileCopyrightText: 2026 SUSE LLC
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */

import { Component } from "react";

import SpaRenderer from "core/spa/spa-renderer";

import { AsyncButton, Button, SubmitButton } from "components/buttons";
import { FromNow } from "components/datetime/FromNow";
import { DeleteDialog } from "components/dialog/DeleteDialog";
import { ModalButton } from "components/dialog/ModalButton";
import { Form } from "components/input/form/Form";
import { Text } from "components/input/text/Text";
import { Messages } from "components/messages/messages";
import { TopPanel } from "components/panels/TopPanel";
import { Column } from "components/table/Column";
import { Table } from "components/table/Table";

import { Utils } from "utils/functions";
import Network from "utils/network";

import { SetupHeader } from "../setup-header";

// See java/core/src/main/resources/com/suse/manager/webui/templates/containerregistry/view.jade
declare global {
  interface Window {
    registryId?: any;
  }
}

const messageMap = {
  repository_tag_arch_required: t("Repository, tag and architecture are required."),
  mirror_exists: t("This repository/tag/architecture is already mirrored."),
  not_found: t("Not found."),
};

const statusLabel = {
  success: t("Success"),
  failed: t("Failed"),
};

type Props = Record<never, never>;

type State = {
  registry?: any;
  mirrors: any[];
  newMirror: any;
  schedule: any;
  messages: any;
  selectedMirror?: any;
};

class ContainerRegistryView extends Component<Props, State> {
  constructor(props: Props) {
    super(props);
    this.state = {
      mirrors: [],
      newMirror: {},
      schedule: { cronExpr: "" },
      messages: [],
    };
  }

  componentDidMount() {
    this.reloadRegistry();
    this.reloadMirrors();
    this.reloadSchedule();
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

  reloadMirrors = () => {
    return Network.get("/rhn/manager/api/admin/containerregistry/" + window.registryId + "/mirrors").then((data) => {
      this.setState({ mirrors: data });
    });
  };

  reloadSchedule = () => {
    return Network.get("/rhn/manager/api/admin/containerregistry/" + window.registryId + "/schedule").then((res) => {
      if (res.success) {
        this.setState({ schedule: res.data });
      }
    });
  };

  showErrors = (data) => {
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

  showSuccess = (text) => {
    this.setState({
      messages: <Messages items={[{ severity: "success", text: text }]} />,
    });
  };

  onAddMirrorChange = (model) => {
    this.setState({ newMirror: model });
  };

  addMirror = (model) => {
    return Network.post("/rhn/manager/api/admin/containerregistry/" + window.registryId + "/mirrors/add", model).then(
      (data) => {
        if (data.success) {
          this.setState({ newMirror: {} });
          this.showSuccess(t("Mirror added."));
          this.reloadMirrors();
        } else {
          this.showErrors(data);
        }
      }
    );
  };

  removeMirror = (mirror) => {
    return Network.post(
      "/rhn/manager/api/admin/containerregistry/" + window.registryId + "/mirrors/remove",
      mirror
    ).then((data) => {
      if (data.success) {
        this.showSuccess(t("Mirror removed."));
        this.reloadMirrors();
      } else {
        this.showErrors(data);
      }
    });
  };

  syncNow = () => {
    return Network.post("/rhn/manager/api/admin/containerregistry/" + window.registryId + "/sync", {}).then((data) => {
      if (data.success) {
        this.showSuccess(t("Synchronization has been scheduled."));
      } else {
        this.showErrors(data);
      }
    });
  };

  onScheduleChange = (model) => {
    this.setState({ schedule: model });
  };

  saveSchedule = (model) => {
    return Network.post("/rhn/manager/api/admin/containerregistry/" + window.registryId + "/schedule", model).then(
      (data) => {
        if (data.success) {
          this.showSuccess(t("Schedule saved."));
          this.reloadSchedule();
        } else {
          this.showErrors(data);
        }
      }
    );
  };

  clearSchedule = () => {
    return this.saveSchedule({ cronExpr: "" });
  };

  selectMirror = (row) => {
    this.setState({ selectedMirror: row });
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
              <a className="btn btn-default" href={`/rhn/manager/admin/setup/containerregistry/edit/${registry.id}`}>
                {t("Edit")}
              </a>
              <AsyncButton id="sync-now" icon="fa-refresh" text={t("Sync now")} action={this.syncNow} />
            </div>
          }
        >
          {this.state.messages}
          <p>
            <strong>{t("URI")}:</strong> {registry.uri}
          </p>
          <p>
            <strong>{t("Credentials")}:</strong> {registry.hasCredentials ? t("Yes") : t("No")}
          </p>

          <h3>{t("Periodic synchronization")}</h3>
          <Form model={this.state.schedule} onChange={this.onScheduleChange} onSubmit={this.saveSchedule}>
            <Text
              name="cronExpr"
              label={t("Cron expression")}
              labelClass="col-md-3"
              divClass="col-md-6"
              hint={t("Leave empty to disable periodic synchronization.")}
            />
            <div className="row">
              <div className="col-md-offset-3 offset-md-3 col-md-6">
                <SubmitButton id="save-schedule" className="btn-primary me-4" text={t("Save schedule")} />
                <Button
                  id="clear-schedule"
                  className="btn-default"
                  text={t("Clear schedule")}
                  handler={this.clearSchedule}
                />
              </div>
            </div>
          </Form>

          <h3>{t("Mirrored repositories")}</h3>
          <Table
            data={this.state.mirrors}
            identifier={(row) => `${row.repository}:${row.tag}:${row.arch}`}
            initialSortColumnKey="repository"
          >
            <Column
              columnKey="repository"
              comparator={Utils.sortByText}
              header={t("Repository")}
              cell={(row) => row.repository}
            />
            <Column columnKey="tag" comparator={Utils.sortByText} header={t("Tag")} cell={(row) => row.tag} />
            <Column columnKey="arch" comparator={Utils.sortByText} header={t("Arch")} cell={(row) => row.arch} />
            <Column
              columnKey="lastSyncStatus"
              comparator={Utils.sortByText}
              header={t("Last sync status")}
              cell={(row) => statusLabel[row.lastSyncStatus] || t("Never synced")}
            />
            <Column
              columnKey="lastSyncDate"
              comparator={Utils.sortByDate}
              header={t("Last sync date")}
              cell={(row) => (row.lastSyncDate ? <FromNow value={row.lastSyncDate} /> : t("never"))}
            />
            <Column columnKey="digest" header={t("Digest")} cell={(row) => row.digest} />
            <Column columnKey="errorMessage" header={t("Error")} cell={(row) => row.errorMessage} />
            <Column
              columnKey="actions"
              columnClass="text-right"
              headerClass="text-right"
              header={t("Actions")}
              cell={(row) => (
                <ModalButton
                  className="btn-default btn-sm"
                  title={t("Remove")}
                  icon="fa-trash"
                  target="remove-mirror-modal"
                  item={row}
                  onClick={this.selectMirror}
                />
              )}
            />
          </Table>

          <h4>{t("Add mirror")}</h4>
          <Form model={this.state.newMirror} onChange={this.onAddMirrorChange} onSubmit={this.addMirror}>
            <Text name="repository" label={t("Repository")} required labelClass="col-md-3" divClass="col-md-6" />
            <Text name="tag" label={t("Tag")} required labelClass="col-md-3" divClass="col-md-6" />
            <Text name="arch" label={t("Arch")} required labelClass="col-md-3" divClass="col-md-6" />
            <div className="row">
              <div className="col-md-offset-3 offset-md-3 col-md-6">
                <SubmitButton id="add-mirror" className="btn-primary" text={t("Add mirror")} />
              </div>
            </div>
          </Form>
        </TopPanel>
        <DeleteDialog
          id="remove-mirror-modal"
          title={t("Remove Mirror")}
          content={
            <span>
              {t("Are you sure you want to stop mirroring")}{" "}
              <strong>
                {this.state.selectedMirror
                  ? `${this.state.selectedMirror.repository}:${this.state.selectedMirror.tag} (${this.state.selectedMirror.arch})`
                  : ""}
              </strong>
              ?
            </span>
          }
          item={this.state.selectedMirror}
          onConfirm={(item) => this.removeMirror(item)}
          onClosePopUp={() => this.selectMirror(undefined)}
        />
      </>
    );
  }
}

export const renderer = () =>
  SpaRenderer.renderNavigationReact(<ContainerRegistryView />, document.getElementById("container-registry-view"));
