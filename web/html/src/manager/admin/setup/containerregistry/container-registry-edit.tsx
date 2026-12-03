/*
 * SPDX-FileCopyrightText: 2026 SUSE LLC
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */

import { Component } from "react";

import SpaRenderer from "core/spa/spa-renderer";

import { Button, SubmitButton } from "components/buttons";
import { DEPRECATED_Check } from "components/input/check/DEPRECATED_Check";
import { Form } from "components/input/form/Form";
import { Password } from "components/input/password/Password";
import { Text } from "components/input/text/Text";
import { Messages } from "components/messages/messages";
import { TopPanel } from "components/panels/TopPanel";

import { Utils } from "utils/functions";
import Network from "utils/network";

import { SetupHeader } from "../setup-header";

// See java/core/src/main/resources/com/suse/manager/webui/templates/containerregistry/edit.jade
declare global {
  interface Window {
    registryId?: any;
  }
}

const messageMap = {
  label_and_uri_required: t("Label and URI are required."),
  label_exists: t("A container registry with this label already exists."),
  uri_required: t("URI is required."),
};

type Props = Record<never, never>;

type State = {
  model: any;
  messages: any;
  initLabel?: any;
  isInvalid?: boolean;
};

class ContainerRegistryEdit extends Component<Props, State> {
  defaultModel: any;

  constructor(props: Props) {
    super(props);
    this.defaultModel = {
      useCredentials: false,
    };

    this.state = {
      model: Object.assign({}, this.defaultModel),
      messages: [],
    };

    if (this.isEdit()) {
      this.setValues(window.registryId);
    }
  }

  isEdit() {
    return window.registryId ? true : false;
  }

  setValues = (id) => {
    Network.get("/rhn/manager/api/admin/containerregistry/" + id).then((res) => {
      if (res.success) {
        const data = res.data;
        this.setState({
          model: Object.assign({}, data, { useCredentials: data.hasCredentials }),
          initLabel: data.label,
        });
      } else {
        window.location.href = "/rhn/manager/admin/setup/containerregistry";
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

  onUpdate = (model) => {
    if (!this.isEdit()) {
      return false;
    }

    model.uri = model.uri.trim();
    return Network.post("/rhn/manager/api/admin/containerregistry/update/" + window.registryId, model).then((data) => {
      if (data.success) {
        Utils.urlBounce("/rhn/manager/admin/setup/containerregistry");
      } else {
        this.showErrors(data);
      }
    });
  };

  onCreate = (model) => {
    if (this.isEdit()) {
      return false;
    }

    model.label = model.label.trim();
    model.uri = model.uri.trim();
    return Network.post("/rhn/manager/api/admin/containerregistry/create", model).then((data) => {
      if (data.success) {
        Utils.urlBounce("/rhn/manager/admin/setup/containerregistry");
      } else {
        this.showErrors(data);
      }
    });
  };

  onFormChange = (model) => {
    this.setState({
      model: model,
    });
  };

  onValidate = (isValid) => {
    this.setState({
      isInvalid: !isValid,
    });
  };

  clearFields = () => {
    this.setState({
      model: Object.assign({}, this.defaultModel),
    });
  };

  renderButtons() {
    const buttons = [
      <Button
        key="clear-btn"
        id="clear-btn"
        className="btn-default"
        text={t("Clear fields")}
        handler={this.clearFields}
      />,
    ];

    if (this.isEdit()) {
      buttons.unshift(
        <SubmitButton
          key="update-btn"
          id="update-btn"
          className="btn-primary me-4"
          text={t("Update")}
          disabled={this.state.isInvalid}
        />
      );
    } else {
      buttons.unshift(
        <SubmitButton
          key="create-btn"
          id="create-btn"
          className="btn-primary me-4"
          text={t("Create")}
          disabled={this.state.isInvalid}
        />
      );
    }

    return buttons;
  }

  render() {
    return (
      <>
        <SetupHeader />
        <TopPanel
          title={
            this.isEdit()
              ? t("Edit Container Registry: {label}", { label: this.state.initLabel })
              : t("Create Container Registry")
          }
          icon="fa fa-pencil"
        >
          {this.state.messages}
          <Form
            model={this.state.model}
            className="container-registry-form"
            onChange={this.onFormChange}
            onSubmit={(e) => (this.isEdit() ? this.onUpdate(e) : this.onCreate(e))}
            onValidate={this.onValidate}
          >
            <Text
              name="label"
              label={t("Label")}
              required
              disabled={this.isEdit()}
              labelClass="col-md-3"
              divClass="col-md-6"
            />
            <Text
              name="uri"
              label={t("Registry URI")}
              required
              hint={
                <span>
                  {t(
                    "The hostname of the upstream registry, without scheme - use 'registry.suse.com' instead of 'https://registry.suse.com'."
                  )}
                </span>
              }
              labelClass="col-md-3"
              divClass="col-md-6"
            />
            <DEPRECATED_Check
              name="useCredentials"
              label={t("Use credentials")}
              divClass="col-md-6 col-md-offset-3 offset-md-3"
            />
            <Text
              name="username"
              label={t("Username")}
              labelClass="col-md-3"
              divClass="col-md-6"
              disabled={!this.state.model.useCredentials}
              required={this.state.model.useCredentials}
            />
            <Password
              name="password"
              label={t("Password")}
              labelClass="col-md-3"
              divClass="col-md-6"
              disabled={!this.state.model.useCredentials}
              required={this.state.model.useCredentials}
            />
            <div className="row">
              <div className="col-md-offset-3 offset-md-3 col-md-6">{this.renderButtons()}</div>
            </div>
          </Form>
        </TopPanel>
      </>
    );
  }
}

export const renderer = () =>
  SpaRenderer.renderNavigationReact(<ContainerRegistryEdit />, document.getElementById("container-registry-edit"));
