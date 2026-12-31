/*
 * SPDX-FileCopyrightText: 2026 SUSE LLC
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */

import { FormikHelpers } from "formik";

import { SubmitButton } from "components/buttons";
import { Field, Form } from "components/formik";

/**
 * The OCI platform architectures the local registry can serve. These are the
 * values recorded for an image, deliberately not derived from anything in the
 * repository path: version-stamped MLM paths carry "x86_64" while the platform
 * is "amd64".
 *
 * Not every repository is built for every architecture, so the server rejects a
 * selection the image does not actually provide rather than publishing a
 * platform entry that points at the wrong image.
 */
export const ARCHITECTURES = [
  { value: "amd64", label: "amd64 (x86_64)" },
  { value: "arm64", label: "arm64 (aarch64)" },
  { value: "s390x", label: "s390x" },
  { value: "ppc64le", label: "ppc64le" },
];

/**
 * A tag whose last dotted component is a number, e.g. "5.2.2" or "3.0-30.15".
 * Its series is everything before that last component. Mirrors the server-side
 * rule so the form can show the pattern the server would derive.
 */
const NUMERIC_TAG = /^(?<series>.+)\.\d+(-\d+)?$/;

export const deriveTagPattern = (tag: string): string => {
  const match = NUMERIC_TAG.exec(tag || "");
  if (!match || !match.groups?.series) {
    return "";
  }
  const escaped = match.groups.series.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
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

/**
 * The kept-previous-count field only accepts a non-negative whole number, or
 * nothing at all to fall back to the global default. A number input still
 * allows "-", "." and "e", so the value is validated rather than trusted.
 */
const validateKeepPreviousCount = (value: string | undefined) => {
  if (!value) {
    return undefined;
  }
  if (!/^\d+$/.test(value)) {
    return t("Use a whole number of tags, or leave the field empty.");
  }
  return undefined;
};

const LABEL_CLASS = "col-md-3";
const FIELD_CLASS = "col-md-6";

type Props = {
  initialValues: ContainerImageFormModel;
  onSubmit: (model: ContainerImageFormModel, helpers: FormikHelpers<ContainerImageFormModel>) => void;
};

/**
 * Form for adding a repository to mirror.
 *
 * The tracking settings only matter while tracking is enabled, so they are
 * disabled rather than hidden: the admin can still see which values are in
 * effect for the image.
 */
export const ContainerImageForm = (props: Props) => (
  <Form<ContainerImageFormModel> initialValues={props.initialValues} onSubmit={props.onSubmit} enableReinitialize>
    {(formik) => {
      const trackLatest = formik.values.trackLatest;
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
            hint={formik.values.tag ? patternHint(formik.values.tag) : undefined}
          />

          {/*
            The checkbox renders its own label next to the box, so it spans the
            input column instead of taking a label column of its own.
          */}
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
