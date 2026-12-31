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
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * One of the OCI platform architectures a mirrored repository publishes.
 *
 * <p>A repository is mirrored as a single {@link ContainerRegistryImage} and
 * every architecture it serves is published in one manifest list under each
 * bare tag, so the local registry can be substituted for the upstream one
 * without any architecture-specific tag suffix.</p>
 */
@Entity
@Table(name = "suseContainerRegistryImageArch")
public class ContainerRegistryImageArch {

    private ContainerRegistryImageArchId id;
    private ContainerRegistryImage image;

    /**
     * Default constructor for Hibernate.
     */
    public ContainerRegistryImageArch() {
    }

    /**
     * @param imageIn the owning image
     * @param archIn the OCI platform architecture
     */
    public ContainerRegistryImageArch(ContainerRegistryImage imageIn, String archIn) {
        ContainerRegistryImageArchId key = new ContainerRegistryImageArchId();
        key.setArch(archIn);
        this.id = key;
        this.image = imageIn;
    }

    /**
     * @return the composite primary key
     */
    @EmbeddedId
    public ContainerRegistryImageArchId getId() {
        return id;
    }

    /**
     * @param idIn the composite primary key to set
     */
    public void setId(ContainerRegistryImageArchId idIn) {
        this.id = idIn;
    }

    /**
     * The owning image. Whose id is copied into the primary key.
     *
     * <p>Derived rather than set by hand: the image may not have an id yet when
     * the architecture is added, and an explicit join column would write
     * image_id twice.</p>
     *
     * @return the owning image
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "image_id", nullable = false)
    @MapsId("imageId")
    public ContainerRegistryImage getImage() {
        return image;
    }

    /**
     * @param imageIn the owning image to set
     */
    public void setImage(ContainerRegistryImage imageIn) {
        this.image = imageIn;
    }

    /**
     * @return the OCI platform architecture, e.g. "amd64"
     */
    @Transient
    public String getArch() {
        return id == null ? null : id.getArch();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ContainerRegistryImageArch castOther)) {
            return false;
        }
        return Objects.equals(id, castOther.id);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    /**
     * Composite primary key of {@link ContainerRegistryImageArch}: the owning
     * image and the architecture.
     */
    @Embeddable
    public static class ContainerRegistryImageArchId implements Serializable {

        private Long imageId;
        private String arch;

        /**
         * Default constructor for Hibernate.
         */
        public ContainerRegistryImageArchId() {
        }

        /**
         * @param imageIdIn the owning image id
         * @param archIn the OCI platform architecture
         */
        public ContainerRegistryImageArchId(Long imageIdIn, String archIn) {
            this.imageId = imageIdIn;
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
            if (!(other instanceof ContainerRegistryImageArchId castOther)) {
                return false;
            }
            return Objects.equals(imageId, castOther.imageId) &&
                    Objects.equals(arch, castOther.arch);
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public int hashCode() {
            return Objects.hash(imageId, arch);
        }
    }
}
