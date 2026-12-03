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
import { SectionToolbar } from "components/section-toolbar/section-toolbar";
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
  image_exists: t("This repository/tag/architecture is already mirrored."),
  not_found: t("Not found."),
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
  registry?: any;
  images: any[];
  newImage: any;
  messages: any;
  selectedImage?: any;
  selectedItems: any[];
  showAddForm: boolean;
};

class ContainerRegistryView extends Component<Props, State> {
  constructor(props: Props) {
    super(props);
    this.state = {
      images: [],
      newImage: {},
      messages: [],
      selectedItems: [],
      showAddForm: false,
    };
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

  onAddImageChange = (model) => {
    this.setState({ newImage: model });
  };

  addImage = (model) => {
    return Network.post("/rhn/manager/api/admin/containerregistry/" + window.registryId + "/images/add", model).then(
      (data) => {
        if (data.success) {
          this.setState((prevState) => ({
            newImage: {},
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

  removeImage = (image) => {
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

  handleSelectItems = (items) => {
    this.setState({ selectedItems: items });
  };

  clearSelection = () => {
    this.setState({ selectedItems: [] });
  };

  toggleAddForm = () => {
    this.setState((prevState) => ({ showAddForm: !prevState.showAddForm }));
  };

  syncIds = (ids) => {
    return Network.post("/rhn/manager/api/admin/containerregistry/" + window.registryId + "/images/sync", ids).then(
      (data) => {
        if (data.success) {
          this.showSuccess(t("Synchronization has been scheduled."));
          this.reloadImages();
        } else {
          this.showErrors(data);
        }
      }
    );
  };

  syncSelected = () => {
    return this.syncIds(this.state.selectedItems).then(() => {
      this.setState({ selectedItems: [] });
    });
  };

  syncOne = (row) => {
    return this.syncIds([row.id]);
  };

  selectImage = (row) => {
    this.setState({ selectedImage: row });
  };

  renderStatus = (row) => {
    if (row.lastSyncStatus === "success") {
      return <i className="fa fa-check-circle text-success" data-bs-toggle="tooltip" title={t("Success")} />;
    }
    if (row.lastSyncStatus === "failed") {
      return (
        <i
          className="fa fa-times-circle-o text-danger"
          data-bs-toggle="tooltip"
          data-bs-custom-class="wide-tooltip"
          title={row.errorMessage || t("Failed")}
        />
      );
    }
    return <i className="fa fa-minus-circle text-muted" data-bs-toggle="tooltip" title={t("Never synced")} />;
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

          <h3>{t("Container Images")}</h3>
          <SectionToolbar>
            <div className="action-button-wrapper">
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
                <Button
                  id="toggle-add-image"
                  icon={this.state.showAddForm ? "fa-minus" : "fa-plus"}
                  className="btn-success"
                  title={t("Add Container Image")}
                  text={t("Add Container Image")}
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
              comparator={Utils.sortByText}
              header={t("Repository")}
              cell={(row) => row.repository}
            />
            <Column columnKey="tag" comparator={Utils.sortByText} header={t("Tag")} cell={(row) => row.tag} />
            <Column columnKey="arch" comparator={Utils.sortByText} header={t("Arch")} cell={(row) => row.arch} />
            <Column
              columnKey="lastSyncDate"
              comparator={Utils.sortByDate}
              header={t("Last sync date")}
              cell={(row) => (row.lastSyncDate ? <FromNow value={row.lastSyncDate} /> : t("never"))}
            />
            <Column columnKey="digest" header={t("Digest")} cell={(row) => row.digest} />
            <Column
              columnKey="sizeBytes"
              comparator={Utils.sortByNumber}
              header={t("Size")}
              cell={(row) => formatSize(row.sizeBytes)}
            />
            <Column columnKey="status" header={t("Status")} cell={(row) => this.renderStatus(row)} />
            <Column
              columnKey="actions"
              columnClass="text-right"
              headerClass="text-right"
              header={t("Actions")}
              cell={(row) => (
                <div className="btn-group">
                  <AsyncButton
                    className="btn-default btn-sm"
                    title={t("Sync")}
                    icon="fa-refresh"
                    action={() => this.syncOne(row)}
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
              <Form model={this.state.newImage} onChange={this.onAddImageChange} onSubmit={this.addImage}>
                <Text name="repository" label={t("Repository")} required labelClass="col-md-3" divClass="col-md-6" />
                <Text name="tag" label={t("Tag")} required labelClass="col-md-3" divClass="col-md-6" />
                <Text name="arch" label={t("Arch")} required labelClass="col-md-3" divClass="col-md-6" />
                <div className="row">
                  <div className="col-md-offset-3 offset-md-3 col-md-6">
                    <SubmitButton id="add-image" className="btn-primary" text={t("Add Container Image")} />
                  </div>
                </div>
              </Form>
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
                  ? `${this.state.selectedImage.repository}:${this.state.selectedImage.tag} (${this.state.selectedImage.arch})`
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
