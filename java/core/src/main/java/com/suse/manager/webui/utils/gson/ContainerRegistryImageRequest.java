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
 * JSON request wrapper identifying a (repository, tag, arch) image mirrored from a container registry.
 */
public class ContainerRegistryImageRequest {

    private String repository;
    private String tag;
    private String arch;

    /**
     * @return the repository path, e.g. "suse/kea"
     */
    public String getRepository() {
        return repository;
    }

    /**
     * @return the tag
     */
    public String getTag() {
        return tag;
    }

    /**
     * @return the OCI platform architecture, e.g. "amd64"
     */
    public String getArch() {
        return arch;
    }
}
