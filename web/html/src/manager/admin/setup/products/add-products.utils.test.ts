/*
 * SPDX-FileCopyrightText: 2026 SUSE LLC
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */

import {
  type DialogProduct,
  type ProductData,
  buildDialogProducts,
  getNoAutoSyncChannels,
  getToggleState,
  isAutoSync,
  setProductAutoSync,
} from "./add-products.utils";

const channel = (label: string, extra = {}) => ({ id: -1, label, name: "Name " + label, optional: false, ...extra });

const products: ProductData[] = [
  {
    identifier: "base",
    label: "Base",
    channels: [channel("base-pool"), channel("base-optional", { optional: true })],
    extensions: [
      {
        identifier: "module",
        label: "Module",
        channels: [channel("module-pool"), channel("module-installer", { optional: true, installerUpdates: true })],
        extensions: [{ identifier: "sub", label: "Sub", channels: [channel("sub-pool")], extensions: [] }],
      },
      { identifier: "other", label: "Other", channels: [channel("other-pool")], extensions: [] },
    ],
  },
];

describe("buildDialogProducts", () => {
  test("nests the selected products and drops the others", () => {
    const result = buildDialogProducts(products, ["base", "module", "sub"]);

    expect(result.map((p) => p.identifier)).toEqual(["base"]);
    expect(result[0].children.map((p) => p.identifier)).toEqual(["module"]);
    expect(result[0].children[0].children.map((p) => p.identifier)).toEqual(["sub"]);
  });

  test("puts a selected product without selected parent at the top level", () => {
    const result = buildDialogProducts(products, ["module", "other"]);

    expect(result.map((p) => p.identifier)).toEqual(["module", "other"]);
  });

  test("lists the mandatory and the installer update channels only", () => {
    const [base] = buildDialogProducts(products, ["base", "module"]);

    expect(base.channels.map((c) => c.label)).toEqual(["base-pool"]);
    expect(base.children[0].channels.map((c) => c.label)).toEqual(["module-pool", "module-installer"]);
  });

  test("marks the channels that already exist", () => {
    const data = [{ identifier: "p", label: "P", channels: [channel("a", { id: 12 }), channel("b")] }];

    const [product] = buildDialogProducts(data, ["p"]);

    expect(product.channels.map((c) => c.existing)).toEqual([true, false]);
  });
});

describe("auto-sync toggles", () => {
  const [base] = buildDialogProducts(
    [
      {
        identifier: "p",
        label: "P",
        channels: [channel("a"), channel("b"), channel("old", { id: 3 })],
        extensions: [],
      },
    ],
    ["p"]
  );

  test("every channel starts with auto-sync on", () => {
    expect(isAutoSync({}, "a")).toBe(true);
    expect(getToggleState(base, {})).toBe("on");
    expect(getNoAutoSyncChannels([base], {})).toEqual([]);
  });

  test("reports a product with some channels off as mixed", () => {
    expect(getToggleState(base, { a: false })).toBe("mixed");
    expect(getNoAutoSyncChannels([base], { a: false })).toEqual(["a"]);
  });

  test("the product toggle sets all its new channels, and leaves existing ones out", () => {
    const off = setProductAutoSync(base, false, {});

    expect(off).toEqual({ a: false, b: false });
    expect(getToggleState(base, off)).toBe("off");
    expect(getNoAutoSyncChannels([base], off)).toEqual(["a", "b"]);
    expect(getToggleState(base, setProductAutoSync(base, true, off))).toBe("on");
  });

  test("a product with only existing channels has nothing to choose", () => {
    const product: DialogProduct = {
      identifier: "p",
      label: "P",
      channels: [{ label: "old", name: "Old", existing: true }],
      children: [],
    };

    expect(getToggleState(product, {})).toBeUndefined();
    expect(getNoAutoSyncChannels([product], { old: false })).toEqual([]);
  });

  test("a channel shared by two products is reported once, with one state", () => {
    const shared = { label: "shared", name: "Shared", existing: false };
    const a: DialogProduct = { identifier: "a", label: "A", channels: [shared], children: [] };
    const b: DialogProduct = { identifier: "b", label: "B", channels: [shared], children: [] };
    const state = setProductAutoSync(a, false, {});

    expect(getToggleState(b, state)).toBe("off");
    expect(getNoAutoSyncChannels([a, b], state)).toEqual(["shared"]);
  });
});
