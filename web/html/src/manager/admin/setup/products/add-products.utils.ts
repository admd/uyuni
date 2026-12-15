/*
 * SPDX-FileCopyrightText: 2026 SUSE LLC
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */

export type ChannelData = {
  /** -1 when the channel does not exist yet */
  id: number;
  label: string;
  name: string;
  optional: boolean;
  /** installer update channels are added together with the product, even when they are optional */
  installerUpdates?: boolean;
};

export type ProductData = {
  identifier: string;
  label: string;
  channels: ChannelData[];
  extensions?: ProductData[];
};

export type DialogChannel = {
  label: string;
  name: string;
  /** an existing channel is shown but never changed */
  existing: boolean;
};

export type DialogProduct = {
  identifier: string;
  label: string;
  channels: DialogChannel[];
  children: DialogProduct[];
};

/** Auto-sync of the channels by label. A channel without an entry has auto-sync on. */
export type AutoSyncByChannel = Record<string, boolean>;

export type ToggleState = "on" | "off" | "mixed";

/**
 * The channels that are added together with a product.
 */
function channelsToAdd(product: ProductData): DialogChannel[] {
  return product.channels
    .filter((channel) => !channel.optional || channel.installerUpdates)
    .map((channel) => ({ label: channel.label, name: channel.name, existing: channel.id !== -1 }));
}

/**
 * Build the products of the dialog: the selected products, nested like in the products page.
 * A selected product without a selected parent is at the top level.
 */
export function buildDialogProducts(products: ProductData[], selectedIdentifiers: string[]): DialogProduct[] {
  return products.flatMap((product) => {
    const children = buildDialogProducts(product.extensions ?? [], selectedIdentifiers);
    if (!selectedIdentifiers.includes(product.identifier)) {
      return children;
    }
    return [{ identifier: product.identifier, label: product.label, channels: channelsToAdd(product), children }];
  });
}

export function isAutoSync(autoSync: AutoSyncByChannel, label: string): boolean {
  return autoSync[label] !== false;
}

function newChannels(product: DialogProduct): DialogChannel[] {
  return product.channels.filter((channel) => !channel.existing);
}

/**
 * Whether the channels of the product are synchronized: all, none or some of them.
 * Undefined when the product has no new channel, so there is nothing to choose.
 */
export function getToggleState(product: DialogProduct, autoSync: AutoSyncByChannel): ToggleState | undefined {
  const channels = newChannels(product);
  if (channels.length === 0) {
    return undefined;
  }
  const on = channels.filter((channel) => isAutoSync(autoSync, channel.label)).length;
  if (on === channels.length) {
    return "on";
  }
  return on === 0 ? "off" : "mixed";
}

/**
 * Turn auto-sync on or off for all the new channels of a product.
 */
export function setProductAutoSync(
  product: DialogProduct,
  value: boolean,
  autoSync: AutoSyncByChannel
): AutoSyncByChannel {
  const result = { ...autoSync };
  newChannels(product).forEach((channel) => {
    result[channel.label] = value;
  });
  return result;
}

function allProducts(products: DialogProduct[]): DialogProduct[] {
  return products.flatMap((product) => [product, ...allProducts(product.children)]);
}

/**
 * The labels of the new channels that must not be synchronized.
 */
export function getNoAutoSyncChannels(products: DialogProduct[], autoSync: AutoSyncByChannel): string[] {
  const labels = allProducts(products).flatMap((product) =>
    newChannels(product)
      .filter((channel) => !isAutoSync(autoSync, channel.label))
      .map((channel) => channel.label)
  );
  return Array.from(new Set(labels));
}
