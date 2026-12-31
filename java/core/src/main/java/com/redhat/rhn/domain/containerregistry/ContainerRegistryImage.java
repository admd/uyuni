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
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * A repository mirrored locally from a {@link ContainerRegistry}, with its architectures
 * and the status of its last sync. The tag advances when the image tracks its series.
 */
@Entity
@Table(name = "suseContainerRegistryImage")
public class ContainerRegistryImage extends BaseDomainHelper {

    /** A tag ending in a dotted number, e.g. "5.2.2" or "3.0-30.15"; "series" is the part before it. */
    private static final Pattern NUMERIC_TAG =
            Pattern.compile("^(?<series>.+)\\.\\d+(-\\d+)?$");

    /**
     * Derive the pattern selecting the series a tag belongs to, so that 5.2.2 follows 5.2.x
     * but never 5.3.x. The Python sync script evaluates it too, so the series is escaped
     * character by character instead of with \Q...\E.
     *
     * @param tag the starting tag
     * @return the derived pattern, or null when the tag has no dotted numeric component
     */
    public static String tagPatternFor(String tag) {
        if (tag == null) {
            return null;
        }
        Matcher matcher = NUMERIC_TAG.matcher(tag);
        if (!matcher.matches()) {
            return null;
        }
        return "^" + escapeRegex(matcher.group("series")) + "\\.\\d+(-\\d+)?$";
    }

    private static String escapeRegex(String literal) {
        return literal.replaceAll("([.\\\\^$|?*+()\\[\\]{}])", "\\\\$1");
    }

    private Long id;
    private ContainerRegistry registry;
    private String repository;
    private String tag;
    private Set<ContainerRegistryImageArch> archEntries = new HashSet<>();
    private boolean trackLatest = true;
    private String tagPattern;
    private Integer keepPreviousCount;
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
     * Plain rows rather than an {@code @ElementCollection}, which made Hibernate re-insert
     * the whole collection on merge. Cascade is MERGE/PERSIST only, so insert errors surface.
     *
     * @return the architecture rows
     */
    @OneToMany(mappedBy = "image", fetch = FetchType.EAGER, orphanRemoval = true,
            cascade = { CascadeType.MERGE, CascadeType.PERSIST })
    public Set<ContainerRegistryImageArch> getArchEntries() {
        return archEntries;
    }

    /**
     * @param archEntriesIn the architecture rows to set
     */
    public void setArchEntries(Set<ContainerRegistryImageArch> archEntriesIn) {
        this.archEntries = archEntriesIn == null ? new HashSet<>() : archEntriesIn;
    }

    /**
     * @return the OCI platform architectures this repository publishes, e.g.
     * ["amd64", "arm64"]
     */
    @Transient
    public Set<String> getArches() {
        return archEntries.stream()
                .map(ContainerRegistryImageArch::getArch)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    /**
     * Replace the architectures, mutating the mapped collection in place.
     *
     * @param archesIn the architectures to set
     */
    public void setArches(Set<String> archesIn) {
        archEntries.clear();
        if (archesIn != null) {
            archesIn.forEach(arch -> archEntries.add(new ContainerRegistryImageArch(this, arch)));
        }
    }

    /**
     * @return whether the tag follows newer releases of its series
     */
    @Column(name = "track_latest")
    public boolean isTrackLatest() {
        return trackLatest;
    }

    /**
     * @param trackLatestIn whether the tag follows newer releases of its series
     */
    public void setTrackLatest(boolean trackLatestIn) {
        this.trackLatest = trackLatestIn;
    }

    /**
     * @return the pattern selecting the tags this image follows, or null when
     * the image is pinned to its tag
     */
    @Column(name = "tag_pattern")
    public String getTagPattern() {
        return tagPattern;
    }

    /**
     * @param tagPatternIn the tag pattern to set
     */
    public void setTagPattern(String tagPatternIn) {
        this.tagPattern = tagPatternIn;
    }

    /**
     * @return how many previous tags to keep locally in addition to the
     * current one, or null to use the global default
     */
    @Column(name = "keep_previous_count")
    public Integer getKeepPreviousCount() {
        return keepPreviousCount;
    }

    /**
     * @param keepPreviousCountIn the number of previous tags to keep
     */
    public void setKeepPreviousCount(Integer keepPreviousCountIn) {
        this.keepPreviousCount = keepPreviousCountIn;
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
     * @return the outcome of the last sync attempt ("success" or "failed"), or null if never synced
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
     * @return whether this image is included in the nightly default sync sweep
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
        if (!(other instanceof ContainerRegistryImage castOther)) {
            return false;
        }
        return new EqualsBuilder().append(registry, castOther.registry)
                                  .append(repository, castOther.repository)
                                  .isEquals();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int hashCode() {
        return new HashCodeBuilder().append(registry)
                                    .append(repository)
                                    .toHashCode();
    }
}

