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

import java.util.List;

/**
 * JSON request wrapper identifying a repository mirrored from a container registry,
 * optionally together with its tag and the architectures to publish.
 */
public class ContainerRegistryImageRequest {

    private String repository;
    private String tag;
    private List<String> arches;
    private Boolean trackLatest;
    private String tagPattern;
    private Integer keepPreviousCount;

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
     * @return the OCI platform architectures to publish, e.g. ["amd64"]
     */
    public List<String> getArches() {
        return arches;
    }

    /**
     * @return whether to follow newer tags of the same series, or null to use the default
     */
    public Boolean getTrackLatest() {
        return trackLatest;
    }

    /**
     * @return the pattern selecting the tags to follow, or null to derive it from the tag
     */
    public String getTagPattern() {
        return tagPattern;
    }

    /**
     * @return how many previous tags to keep locally, or null to use the global default
     */
    public Integer getKeepPreviousCount() {
        return keepPreviousCount;
    }
}
