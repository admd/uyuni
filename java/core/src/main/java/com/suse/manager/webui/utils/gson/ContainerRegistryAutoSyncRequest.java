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
package com.suse.manager.webui.utils.gson;

/**
 * JSON request switching the automatic synchronization of an image on or off.
 */
public class ContainerRegistryAutoSyncRequest {

    private Boolean autoSync;

    /**
     * @return whether the image is synchronized automatically, or null if missing
     */
    public Boolean getAutoSync() {
        return autoSync;
    }
}
