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

import java.util.Optional;

/**
 * Notification data for container registry sync failure.
 */
public class ContainerRegistrySyncFailed implements NotificationData {

    private Long registryId;
    private String registryLabel;
    private String details;

    /**
     * Constructor
     * @param registryIdIn id of the registry that failed
     * @param registryLabelIn label of the registry that failed
     * @param detailsIn details if available
     */
    public ContainerRegistrySyncFailed(Long registryIdIn, String registryLabelIn, String detailsIn) {
        this.registryId = registryIdIn;
        this.registryLabel = registryLabelIn;
        this.details = Optional.ofNullable(detailsIn).orElse("");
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
        return LocalizationService.getInstance().getMessage("notification.containerregistrysyncfailed",
                getRegistryLabel());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getDetails() {
        if (details != null) {
            return String.format("<pre>%s</pre>", details);
        }
        return "";
    }

    @Override
    public boolean isActionable() {
        return true;
    }
}
