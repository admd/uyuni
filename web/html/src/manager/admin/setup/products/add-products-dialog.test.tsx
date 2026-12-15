/*
 * SPDX-FileCopyrightText: 2026 SUSE LLC
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */

import { click, render, screen } from "utils/test-utils";

import { type DialogProduct } from "./add-products.utils";
import { AddProductsDialog } from "./add-products-dialog";

const products: DialogProduct[] = [
  {
    identifier: "base",
    label: "Base product",
    channels: [
      { label: "base-pool", name: "Base pool", existing: false },
      { label: "base-updates", name: "Base updates", existing: false },
      { label: "base-old", name: "Base old", existing: true },
    ],
    children: [
      {
        identifier: "module",
        label: "Module product",
        channels: [{ label: "module-pool", name: "Module pool", existing: false }],
        children: [],
      },
    ],
  },
];

describe("AddProductsDialog", () => {
  test("confirming without changes keeps auto-sync on for all the channels", async () => {
    const onConfirm = jest.fn();
    render(<AddProductsDialog products={products} onClose={jest.fn()} onConfirm={onConfirm} />);

    await click(screen.getByText("Confirm"));

    expect(onConfirm).toHaveBeenCalledWith([]);
  });

  test("shows the products as a tree, with the channels hidden until expanded", async () => {
    render(<AddProductsDialog products={products} onClose={jest.fn()} onConfirm={jest.fn()} />);

    expect(screen.getByText("Base product")).toBeTruthy();
    expect(screen.getByText("Module product")).toBeTruthy();
    expect(screen.queryByText("Base pool")).toBeNull();

    await click(screen.getAllByTitle("Show channels")[0]);

    expect(screen.getByText("Base pool")).toBeTruthy();
    expect(screen.getByText(/Base old/)).toBeTruthy();
  });

  test("the product toggle turns all its new channels off", async () => {
    const onConfirm = jest.fn();
    render(<AddProductsDialog products={products} onClose={jest.fn()} onConfirm={onConfirm} />);

    await click(screen.getByText("Auto-sync (2 of 2 channels)"));
    expect(screen.getByText("Auto-sync (0 of 2 channels)")).toBeTruthy();
    await click(screen.getByText("Confirm"));

    expect(onConfirm).toHaveBeenCalledWith(["base-pool", "base-updates"]);
  });

  test("a single channel can be turned off", async () => {
    const onConfirm = jest.fn();
    render(<AddProductsDialog products={products} onClose={jest.fn()} onConfirm={onConfirm} />);

    await click(screen.getAllByTitle("Show channels")[0]);
    await click(screen.getByText("Base updates"));
    expect(screen.getByText("Auto-sync (1 of 2 channels)")).toBeTruthy();
    await click(screen.getByText("Confirm"));

    expect(onConfirm).toHaveBeenCalledWith(["base-updates"]);
  });

  test("cancel does not confirm", async () => {
    const onConfirm = jest.fn();
    const onClose = jest.fn();
    render(<AddProductsDialog products={products} onClose={onClose} onConfirm={onConfirm} />);

    await click(screen.getByText("Cancel"));

    expect(onClose).toHaveBeenCalled();
    expect(onConfirm).not.toHaveBeenCalled();
  });
});
