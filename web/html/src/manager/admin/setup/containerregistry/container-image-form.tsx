/*
 * SPDX-FileCopyrightText: 2026 SUSE LLC
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */

import { FormikHelpers } from "formik";

import { SubmitButton } from "components/buttons";
import { Field, Form } from "components/formik";

/** OCI platform names, which differ from repository path names (x86_64 vs amd64). */
const ARCHITECTURES = [
  { value: "amd64", label: "amd64 (x86_64)" },
  { value: "arm64", label: "arm64 (aarch64)" },
  { value: "s390x", label: "s390x" },
  { value: "ppc64le", label: "ppc64le" },
];

/** Mirrors the server rule: the series is everything before the last dotted number. */
const NUMERIC_TAG = /^(?<series>.+)\.\d+(-\d+)?$/;

export const deriveTagPattern = (tag: string): string => {
  const match = NUMERIC_TAG.exec(tag);
  if (!match) {
    return "";
  }
  const escaped = match.groups!.series.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  return `^${escaped}\\.\\d+(-\\d+)?$`;
};

const patternHint = (tag: string): string => {
  const pattern = deriveTagPattern(tag);
  if (!pattern) {
    return t("This tag has no version series, so the image is mirrored as it is.");
  }
  return t("Follows {pattern}", { pattern });
};

export type ContainerImageFormModel = {
  repository: string;
  arches: string[];
  tag: string;
  trackLatest: boolean;
  tagPattern: string;
  keepPreviousCount: string;
};

export const emptyContainerImageFormModel = (): ContainerImageFormModel => ({
  repository: "",
  arches: [],
  tag: "",
  trackLatest: true,
  tagPattern: "",
  keepPreviousCount: "",
});

/** A number input still accepts "-", "." and "e", so only whole numbers are allowed. */
export const validateKeepPreviousCount = (value?: string) =>
  value && !/^\d+$/.test(value) ? t("Use a whole number of tags, or leave the field empty.") : undefined;

const LABEL_CLASS = "col-md-3";
const FIELD_CLASS = "col-md-6";

type Props = {
  initialValues: ContainerImageFormModel;
  onSubmit: (model: ContainerImageFormModel, helpers: FormikHelpers<ContainerImageFormModel>) => void;
};

/** Form for adding a repository to mirror; tracking settings are disabled while tracking is off. */
export const ContainerImageForm = (props: Props) => (
  <Form<ContainerImageFormModel> initialValues={props.initialValues} onSubmit={props.onSubmit}>
    {({ values }) => {
      const { tag, trackLatest } = values;
      return (
        <>
          <Field
            name="repository"
            label={t("Repository")}
            required
            labelClass={LABEL_CLASS}
            divClass={FIELD_CLASS}
            placeholder="suse/kea"
          />

          <Field
            name="arches"
            label={t("Architectures")}
            required
            labelClass={LABEL_CLASS}
            divClass={FIELD_CLASS}
            as={Field.Select}
            isMulti
            options={ARCHITECTURES}
            hint={t("Only the architectures the image is actually published for can be mirrored.")}
          />

          <Field
            name="tag"
            label={t("Starting tag")}
            required
            labelClass={LABEL_CLASS}
            divClass={FIELD_CLASS}
            placeholder="5.2.0"
            hint={tag ? patternHint(tag) : undefined}
          />

          <Field
            name="trackLatest"
            label={t("Follow newer releases of this series")}
            labelClass={LABEL_CLASS}
            divClass={FIELD_CLASS}
            as={Field.Check}
          />

          <Field
            name="tagPattern"
            label={t("Tag pattern")}
            labelClass={LABEL_CLASS}
            divClass={FIELD_CLASS}
            disabled={!trackLatest}
            hint={t("Empty follows the series of the starting tag.")}
          />

          <Field
            name="keepPreviousCount"
            label={t("Previous tags kept")}
            labelClass={LABEL_CLASS}
            divClass={FIELD_CLASS}
            disabled={!trackLatest}
            type="number"
            validate={validateKeepPreviousCount}
            hint={t("Older tags kept besides the newest. Empty uses the default.")}
          />

          <div className="row">
            <div className={`${FIELD_CLASS} offset-md-3 col-md-offset-3`}>
              <SubmitButton id="add-image" className="btn-primary" text={t("Add Container Image")} />
            </div>
          </div>
        </>
      );
    }}
  </Form>
);
