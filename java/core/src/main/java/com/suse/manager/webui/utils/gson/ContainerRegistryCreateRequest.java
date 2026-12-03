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
 * JSON request wrapper for container registries.
 */
public class ContainerRegistryCreateRequest {

    private String label;
    private String uri;
    private String username;
    private String password;
    private boolean useCredentials;

    /**
     * @return the label
     */
    public String getLabel() {
        return label;
    }

    /**
     * @return the uri
     */
    public String getUri() {
        return uri;
    }

    /**
     * @return the username
     */
    public String getUsername() {
        return username;
    }

    /**
     * @return the password
     */
    public String getPassword() {
        return password;
    }

    /**
     * @return whether credentials should be set on the registry
     */
    public boolean isUseCredentials() {
        return useCredentials;
    }
}
