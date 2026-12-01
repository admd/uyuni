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

import com.redhat.rhn.domain.BaseDomainHelper;

import org.apache.commons.lang3.builder.EqualsBuilder;
import org.apache.commons.lang3.builder.HashCodeBuilder;

import java.util.Date;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A single (repository, tag, architecture) tuple mirrored locally from a
 * {@link ContainerRegistry}, along with the status of its last sync attempt.
 */
@Entity
@Table(name = "suseContainerRegistryMirror")
public class ContainerRegistryMirror extends BaseDomainHelper {

    /** Last sync attempt succeeded. */
    public static final String STATUS_SUCCESS = "success";
    /** Last sync attempt failed. */
    public static final String STATUS_FAILED = "failed";

    private Long id;
    private ContainerRegistry registry;
    private String repository;
    private String tag;
    private String arch;
    private Date lastSyncDate;
    private String lastSyncStatus;
    private String digest;
    private Long sizeBytes;
    private String errorMessage;
    private boolean autoSync;

    /**
     * @return the id
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long getId() {
        return id;
    }

    /**
     * @param idIn the id to set
     */
    public void setId(Long idIn) {
        this.id = idIn;
    }

    /**
     * @return the registry this repository is mirrored from
     */
    @ManyToOne
    @JoinColumn(name = "registry_id")
    public ContainerRegistry getRegistry() {
        return registry;
    }

    /**
     * @param registryIn the registry to set
     */
    public void setRegistry(ContainerRegistry registryIn) {
        this.registry = registryIn;
    }

    /**
     * @return the repository path, e.g. "suse/kea"
     */
    @Column(name = "repository")
    public String getRepository() {
        return repository;
    }

    /**
     * @param repositoryIn the repository to set
     */
    public void setRepository(String repositoryIn) {
        this.repository = repositoryIn;
    }

    /**
     * @return the tag
     */
    @Column(name = "tag")
    public String getTag() {
        return tag;
    }

    /**
     * @param tagIn the tag to set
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
     * @param archIn the arch to set
     */
    public void setArch(String archIn) {
        this.arch = archIn;
    }

    /**
     * @return the date of the last sync attempt, or null if never synced
     */
    @Column(name = "last_sync_date")
    public Date getLastSyncDate() {
        return lastSyncDate;
    }

    /**
     * @param lastSyncDateIn the lastSyncDate to set
     */
    public void setLastSyncDate(Date lastSyncDateIn) {
        this.lastSyncDate = lastSyncDateIn;
    }

    /**
     * @return the outcome of the last sync attempt
     * ({@link #STATUS_SUCCESS}/{@link #STATUS_FAILED}), or null if never synced
     */
    @Column(name = "last_sync_status")
    public String getLastSyncStatus() {
        return lastSyncStatus;
    }

    /**
     * @param lastSyncStatusIn the lastSyncStatus to set
     */
    public void setLastSyncStatus(String lastSyncStatusIn) {
        this.lastSyncStatus = lastSyncStatusIn;
    }

    /**
     * @return the manifest digest of the last successfully synced image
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
     * @return the size in bytes of the last successfully synced image
     */
    @Column(name = "size_bytes")
    public Long getSizeBytes() {
        return sizeBytes;
    }

    /**
     * @param sizeBytesIn the sizeBytes to set
     */
    public void setSizeBytes(Long sizeBytesIn) {
        this.sizeBytes = sizeBytesIn;
    }

    /**
     * @return the error message of the last failed sync attempt
     */
    @Column(name = "error_message")
    public String getErrorMessage() {
        return errorMessage;
    }

    /**
     * @param errorMessageIn the errorMessage to set
     */
    public void setErrorMessage(String errorMessageIn) {
        this.errorMessage = errorMessageIn;
    }

    /**
     * @return whether this mirror is included in the nightly default sync sweep
     */
    @Column(name = "auto_sync")
    public boolean getAutoSync() {
        return autoSync;
    }

    /**
     * @param autoSyncIn the autoSync to set
     */
    public void setAutoSync(boolean autoSyncIn) {
        this.autoSync = autoSyncIn;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean equals(final Object other) {
        if (!(other instanceof ContainerRegistryMirror castOther)) {
            return false;
        }
        return new EqualsBuilder().append(registry, castOther.registry)
                                  .append(repository, castOther.repository)
                                  .append(tag, castOther.tag)
                                  .append(arch, castOther.arch)
                                  .isEquals();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int hashCode() {
        return new HashCodeBuilder().append(registry)
                                    .append(repository)
                                    .append(tag)
                                    .append(arch)
                                    .toHashCode();
    }
}
