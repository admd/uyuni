/*
 * SPDX-FileCopyrightText: 2026 SUSE LLC
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */

import { Component } from "react";

import SpaRenderer from "core/spa/spa-renderer";

import { AsyncButton, LinkButton } from "components/buttons";
import { DeleteDialog } from "components/dialog/DeleteDialog";
import { ModalButton } from "components/dialog/ModalButton";
import { Messages } from "components/messages/messages";
import { TopPanel } from "components/panels/TopPanel";
import { Column } from "components/table/Column";
import { SearchField } from "components/table/SearchField";
import { Table } from "components/table/Table";

import { Utils } from "utils/functions";
import Network from "utils/network";

import { SetupHeader } from "../setup-header";

const messageMap = {
  not_found: t("Container registry cannot be found."),
  delete_success: t("Container registry has been deleted."),
  delete_success_p: t("Container registries have been deleted."),
};

type Props = Record<never, never>;

type ContainerRegistry = {
  id: number;
  label: string;
  uri: string;
  isDefault: boolean;
  hasCredentials: boolean;
  imageCount: number;
};

type State = {
  messages: React.ReactNode;
  registries: ContainerRegistry[];
  selectedItems: number[];
  selected?: ContainerRegistry;
};

class ContainerRegistries extends Component<Props, State> {
  constructor(props) {
    super(props);
    this.state = {
      messages: [],
      registries: [],
      selectedItems: [],
    };
  }

  componentDidMount() {
    this.reloadData();
  }

  searchData(row: ContainerRegistry, criteria?: string) {
    return !criteria || row.label.toLocaleLowerCase().includes(criteria.toLocaleLowerCase());
  }

  reloadData = () => {
    Network.get("/rhn/manager/api/admin/containerregistry").then((data) => {
      this.setState({
        registries: data,
      });
    });
    this.clearMessages();
  };

  clearMessages() {
    this.setState({
      messages: [],
    });
  }

  handleSelectItems = (items: number[]) => {
    this.setState({
      selectedItems: items,
    });
  };

  selectRegistry = (row?: ContainerRegistry) => {
    this.setState({
      selected: row,
    });
  };

  deleteRegistries = (idList: number[]) => {
    return Network.post("/rhn/manager/api/admin/containerregistry/delete", idList).then((data) => {
      if (data.success) {
        this.setState((prevState) => ({
          messages: (
            <Messages
              items={[
                {
                  severity: "success",
                  text: messageMap[idList.length > 1 ? "delete_success_p" : "delete_success"],
                },
              ]}
            />
          ),
          registries: prevState.registries.filter((registry) => !idList.includes(registry.id)),
          selectedItems: prevState.selectedItems.filter((item) => !idList.includes(item)),
        }));
      } else {
        this.setState({
          messages: (
            <Messages
              items={data.messages.map((msg) => {
                return { severity: "error", text: messageMap[msg] || msg };
              })}
            />
          ),
        });
      }
    });
  };

  render() {
    const panelButtons = (
      <div className="pull-right btn-group">
        {this.state.selectedItems.length > 0 && (
          <ModalButton
            id="delete-selected"
            icon="fa-trash"
            className="btn-default"
            text={t("Delete")}
            title={t("Delete Container Registries")}
            target="delete-selected-modal"
          />
        )}
        <AsyncButton id="reload" icon="fa-refresh" text={t("Refresh")} action={this.reloadData} />
        <LinkButton
          id="create"
          icon="fa-plus"
          className="btn-primary"
          title={t("Create Container Registry")}
          text={t("Create Container Registry")}
          href="/rhn/manager/admin/setup/containerregistry/create"
        />
      </div>
    );

    return (
      <>
        <SetupHeader />
        <TopPanel title={t("Container Registries")} icon="fa-list" button={panelButtons}>
          {this.state.messages}
          <Table
            data={this.state.registries}
            identifier={(registry) => registry.id}
            initialSortColumnKey="label"
            searchField={<SearchField filter={this.searchData} />}
            selectable
            selectedItems={this.state.selectedItems}
            onSelect={this.handleSelectItems}
          >
            <Column
              columnKey="label"
              width="30%"
              comparator={Utils.sortByText}
              header={t("Label")}
              cell={(row) => (
                <>
                  <a className="js-spa" href={`/rhn/manager/admin/setup/containerregistry/view/${row.id}`}>
                    {row.label}
                  </a>
                  {row.isDefault && (
                    <span
                      className="label label-info ms-2"
                      title={t("The default registry is provided with the product and cannot be deleted.")}
                    >
                      {t("default")}
                    </span>
                  )}
                </>
              )}
            />
            <Column
              columnKey="uri"
              width="30%"
              comparator={Utils.sortByText}
              header={t("URI")}
              cell={(row) => row.uri}
            />
            <Column
              columnKey="hasCredentials"
              width="15%"
              header={t("Credentials")}
              cell={(row) => (row.hasCredentials ? t("Yes") : t("No"))}
            />
            <Column
              columnKey="imageCount"
              width="10%"
              comparator={Utils.sortByNumber}
              header={t("Images")}
              cell={(row) => row.imageCount}
            />
            <Column
              columnKey="actions"
              width="15%"
              columnClass="text-right"
              headerClass="text-right"
              header={t("Actions")}
              cell={(row) => {
                return (
                  <div className="btn-group">
                    <LinkButton
                      className="btn-default btn-sm"
                      title={t("Edit")}
                      icon="fa-edit"
                      href={`/rhn/manager/admin/setup/containerregistry/edit/${row.id}`}
                    />
                    <ModalButton
                      className="btn-default btn-sm"
                      title={row.isDefault ? t("The default registry cannot be deleted") : t("Delete")}
                      icon="fa-trash"
                      target="delete-modal"
                      item={row}
                      disabled={row.isDefault}
                      onClick={this.selectRegistry}
                    />
                  </div>
                );
              }}
            />
          </Table>
        </TopPanel>
        <DeleteDialog
          id="delete-modal"
          title={t("Delete Container Registry")}
          content={
            <span>
              {t("Are you sure you want to delete registry")}{" "}
              <strong>{this.state.selected ? this.state.selected.label : ""}</strong>?
            </span>
          }
          item={this.state.selected}
          onConfirm={(item) => this.deleteRegistries([item.id])}
          onClosePopUp={() => this.selectRegistry(undefined)}
        />
        <DeleteDialog
          id="delete-selected-modal"
          title={t("Delete Selected Registries")}
          content={
            <span>
              {this.state.selectedItems.length === 1
                ? t("Are you sure you want to delete the selected registry?")
                : t("Are you sure you want to delete selected registries? ({count} registries selected)", {
                    count: this.state.selectedItems.length,
                  })}
            </span>
          }
          onConfirm={() => this.deleteRegistries(this.state.selectedItems)}
        />
      </>
    );
  }
}

export const renderer = () =>
  SpaRenderer.renderNavigationReact(<ContainerRegistries />, document.getElementById("container-registries"));
