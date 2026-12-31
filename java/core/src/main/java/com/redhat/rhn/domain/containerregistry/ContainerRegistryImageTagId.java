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
package com.redhat.rhn.domain.containerregistry;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * Composite primary key of {@link ContainerRegistryImageTag}: the owning image,
 * the tag name and the architecture.
 *
 * <p>A tag is published as a manifest list, and each of its manifests is a
 * different image with its own digest and size, so the architecture is part of
 * the identity.</p>
 */
@Embeddable
public class ContainerRegistryImageTagId implements Serializable {

    private Long imageId;
    private String tag;
    private String arch;

    /**
     * Default constructor for Hibernate.
     */
    public ContainerRegistryImageTagId() {
    }

    /**
     * @param imageIdIn the owning image id
     * @param tagIn the tag name
     * @param archIn the OCI platform architecture
     */
    public ContainerRegistryImageTagId(Long imageIdIn, String tagIn, String archIn) {
        this.imageId = imageIdIn;
        this.tag = tagIn;
        this.arch = archIn;
    }

    /**
     * @return the owning image id
     */
    @Column(name = "image_id")
    public Long getImageId() {
        return imageId;
    }

    /**
     * @param imageIdIn the owning image id to set
     */
    public void setImageId(Long imageIdIn) {
        this.imageId = imageIdIn;
    }

    /**
     * @return the tag name
     */
    @Column(name = "tag")
    public String getTag() {
        return tag;
    }

    /**
     * @param tagIn the tag name to set
     */
    public void setTag(String tagIn) {
        this.tag = tagIn;
    }

    /**
     * @return the OCI platform architecture, e.g. "amd64"
     */
    @Column(name = "arch")
    public String getArch() {
        return arch;
    }

    /**
     * @param archIn the architecture to set
     */
    public void setArch(String archIn) {
        this.arch = archIn;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ContainerRegistryImageTagId that)) {
            return false;
        }
        return Objects.equals(imageId, that.imageId) &&
                Objects.equals(tag, that.tag) &&
                Objects.equals(arch, that.arch);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int hashCode() {
        return Objects.hash(imageId, tag, arch);
    }
}
