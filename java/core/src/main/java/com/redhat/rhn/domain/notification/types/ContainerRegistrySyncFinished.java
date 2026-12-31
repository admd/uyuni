/*
 * Copyright (c) 2026 SUSE LLC
 *
 * This software is licensed to you under the GNU General Public License,
 * version 2 (GPLv2). There is NO WARRANTY for this software, express or
 * implied, including the implied warranties of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. You should have received a copy of GPLv2
 * along with this software; if not, see
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.txt.
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */
package com.redhat.rhn.domain.notification.types;

import com.redhat.rhn.common.localization.LocalizationService;

/**
 * Notification data for container registry sync finish.
 */
public class ContainerRegistrySyncFinished implements NotificationData {

    private Long registryId;
    private String registryLabel;

    /**
     * Constructor
     * @param registryIdIn id of the registry that finished syncing
     * @param registryLabelIn label of the registry that finished syncing
     */
    public ContainerRegistrySyncFinished(Long registryIdIn, String registryLabelIn) {
        this.registryId = registryIdIn;
        this.registryLabel = registryLabelIn;
    }

    /**
     * @return the registry id
     */
    public Long getRegistryId() {
        return registryId;
    }

    /**
     * @return the registry label
     */
    public String getRegistryLabel() {
        return registryLabel;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getSummary() {
        return LocalizationService.getInstance().getMessage("notification.containerregistrysyncfinished",
                getRegistryLabel());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getDetails() {
        return "";
    }
}
