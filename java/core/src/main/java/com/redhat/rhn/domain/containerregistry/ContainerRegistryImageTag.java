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

import org.apache.commons.lang3.builder.EqualsBuilder;
import org.apache.commons.lang3.builder.HashCodeBuilder;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A local tag currently held by a mirrored repository, besides the current one
 * recorded on {@link ContainerRegistryImage} itself.
 *
 * <p>This is a snapshot written by the sync script and kept for display; the
 * local registry remains the source of truth for what actually exists.</p>
 */
@Entity
@Table(name = "suseContainerRegistryImageTag")
public class ContainerRegistryImageTag {

    private ContainerRegistryImageTagId id;
    private ContainerRegistryImage image;
    private String digest;
    private Long sizeBytes;

    /**
     * @return the composite primary key
     */
    @EmbeddedId
    public ContainerRegistryImageTagId getId() {
        return id;
    }

    /**
     * @param idIn the composite primary key to set
     */
    public void setId(ContainerRegistryImageTagId idIn) {
        this.id = idIn;
    }

    /**
     * @return the image this tag belongs to
     */
    @ManyToOne
    @JoinColumn(name = "image_id", insertable = false, updatable = false)
    public ContainerRegistryImage getImage() {
        return image;
    }

    /**
     * @param imageIn the image to set
     */
    public void setImage(ContainerRegistryImage imageIn) {
        this.image = imageIn;
    }

    /**
     * @return the tag name, without the architecture suffix
     */
    public String getTag() {
        return id == null ? null : id.getTag();
    }

    /**
     * @return the manifest digest of this tag
     */
    @Column(name = "digest")
    public String getDigest() {
        return digest;
    }

    /**
     * @param digestIn the digest to set
     */
    public void setDigest(String digestIn) {
        this.digest = digestIn;
    }

    /**
     * @return the size in bytes of this tag
     */
    @Column(name = "size_bytes")
    public Long getSizeBytes() {
        return sizeBytes;
    }

    /**
     * @param sizeBytesIn the size in bytes to set
     */
    public void setSizeBytes(Long sizeBytesIn) {
        this.sizeBytes = sizeBytesIn;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean equals(final Object other) {
        if (!(other instanceof ContainerRegistryImageTag castOther)) {
            return false;
        }
        return new EqualsBuilder().append(id, castOther.id).isEquals();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int hashCode() {
        return new HashCodeBuilder().append(id).toHashCode();
    }
}
