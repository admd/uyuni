/*
 * SPDX-FileCopyrightText: 2026 SUSE LLC
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */

import { useState } from "react";

import { DangerDialog } from "components/dialog/DangerDialog";
import { Messages, Utils as MessagesUtils } from "components/messages/messages";
import { Toggler } from "components/toggler";

import {
  type AutoSyncByChannel,
  type DialogProduct,
  getNoAutoSyncChannels,
  getToggleState,
  isAutoSync,
  setProductAutoSync,
} from "./add-products.utils";

type ProductRowProps = {
  product: DialogProduct;
  autoSync: AutoSyncByChannel;
  onChange: (autoSync: AutoSyncByChannel) => void;
};

const ProductRow = ({ product, autoSync, onChange }: ProductRowProps) => {
  const [expanded, setExpanded] = useState(false);
  const toggleState = getToggleState(product, autoSync);
  const newChannels = product.channels.filter((channel) => !channel.existing);
  const syncedCount = newChannels.filter((channel) => isAutoSync(autoSync, channel.label)).length;

  return (
    <li className="add-products-product">
      <div>
        <button
          type="button"
          className="btn btn-link"
          title={expanded ? t("Hide channels") : t("Show channels")}
          onClick={() => setExpanded(!expanded)}
        >
          <i className={"fa " + (expanded ? "fa-chevron-down" : "fa-chevron-right")} />
        </button>
        <strong>{product.label}</strong>
        &nbsp;
        {toggleState === undefined ? (
          <span className="text-muted">{t("All channels are already added")}</span>
        ) : (
          <Toggler
            value={toggleState === "on"}
            handler={(value) => onChange(setProductAutoSync(product, value, autoSync))}
            text={t("Auto-sync ({synced} of {total} channels)", { synced: syncedCount, total: newChannels.length })}
          />
        )}
      </div>
      {expanded ? (
        <ul className="list-unstyled add-products-channels">
          {product.channels.map((channel) => (
            <li key={channel.label} title={channel.label}>
              {channel.existing ? (
                <span className="text-muted">
                  {channel.name} ({t("already added")})
                </span>
              ) : (
                <Toggler
                  value={isAutoSync(autoSync, channel.label)}
                  handler={(value) => onChange({ ...autoSync, [channel.label]: value })}
                  text={channel.name}
                />
              )}
            </li>
          ))}
        </ul>
      ) : null}
      {product.children.length > 0 ? (
        <ul className="list-unstyled add-products-children">
          {product.children.map((child) => (
            <ProductRow key={child.identifier} product={child} autoSync={autoSync} onChange={onChange} />
          ))}
        </ul>
      ) : null}
    </li>
  );
};

type Props = {
  products: DialogProduct[];
  onClose: () => void;
  /** called with the labels of the new channels that must not be synchronized */
  onConfirm: (noAutoSyncChannels: string[]) => void;
};

/**
 * Asks which channels of the selected products are synchronized right after they are added.
 * Mount it only while it is open: it starts with auto-sync on for every channel.
 */
export const AddProductsDialog = ({ products, onClose, onConfirm }: Props) => {
  const [autoSync, setAutoSync] = useState<AutoSyncByChannel>({});

  return (
    <DangerDialog
      id="add-products-dialog"
      isOpen
      title={t("Add products")}
      content={
        <>
          <Messages
            items={MessagesUtils.info(
              t(
                "Channels with auto-sync on are synchronized right away. The other channels are only created, " +
                  "and are synchronized when you start a synchronization or turn auto-sync on."
              )
            )}
          />
          <ul className="list-unstyled">
            {products.map((product) => (
              <ProductRow key={product.identifier} product={product} autoSync={autoSync} onChange={setAutoSync} />
            ))}
          </ul>
        </>
      }
      submitText={t("Confirm")}
      btnClass="btn-primary"
      onConfirm={() => onConfirm(getNoAutoSyncChannels(products, autoSync))}
      onClose={onClose}
    />
  );
};
