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
 * A single repository mirrored locally from a {@link ContainerRegistry}, along
 * with the architectures it publishes and the status of its last sync attempt.
 *
 * <p>The tag it points at advances over time when the image tracks newer
 * releases of its series, so the tag is state rather than identity.</p>
 */
@Entity
@Table(name = "suseContainerRegistryImage")
public class ContainerRegistryImage extends BaseDomainHelper {

    /** Last sync attempt succeeded. */
    public static final String STATUS_SUCCESS = "success";

    /**
     * A tag whose last dotted component is a number, e.g. "5.2.2" or
     * "3.0-30.15". Group "series" is everything before that last component.
     */
    private static final Pattern NUMERIC_TAG =
            Pattern.compile("^(?<series>.+)\\.\\d+(-\\d+)?$");

    /**
     * Derive the pattern selecting the series a tag belongs to.
     *
     * <p>The series is everything up to the last dotted component, so a start
     * tag of 5.2.2 selects 5.2.x and never jumps to 5.3.x. A trailing build
     * suffix such as the "-1" of "5.1.3-1" is part of the same series.</p>
     *
     * <p>The pattern is also evaluated by the Python synchronization script,
     * which does not understand Java's \Q...\E quoting, so the literal series is
     * escaped one metacharacter at a time instead.</p>
     *
     * @param tag the starting tag
     * @param track whether the image tracks newer tags at all
     * @return the derived pattern, or null when the tag has no dotted numeric
     * component and therefore cannot be tracked
     */
    public static String tagPatternFor(String tag, boolean track) {
        if (!track || tag == null) {
            return null;
        }
        Matcher matcher = NUMERIC_TAG.matcher(tag);
        if (!matcher.matches()) {
            return null;
        }
        return "^" + escapeRegex(matcher.group("series")) + "\\.\\d+(-\\d+)?$";
    }

    /**
     * Escape the characters that are special to both Java and Python regexes.
     *
     * @param literal the literal text to escape
     * @return the escaped text
     */
    private static String escapeRegex(String literal) {
        return literal.replaceAll("([.\\\\^$|?*+()\\[\\]{}])", "\\\\$1");
    }
    /** Last sync attempt failed. */
    public static final String STATUS_FAILED = "failed";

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
     * The architectures this repository publishes.
     *
     * <p>Plain rows rather than an {@code @ElementCollection}: the same table is
     * also mapped as {@link ContainerRegistryImageArch}, and declaring both made
     * Hibernate delete and reinsert the whole collection whenever the image was
     * merged, which lost architectures.</p>
     *
     * <p>There must be a cascade, because the rows are created by {@link
     * #setArches} as new, transient instances that hang off this association:
     * without one they are never written and the repository ends up with no
     * architectures at all, which the sync then reports as "no architectures are
     * selected". It is {@code MERGE} and {@code PERSIST} rather than {@code ALL}
     * so that a failing insert surfaces as its own database error instead of
     * being retried through the remove path until the stack overflows.</p>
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
     * Replace the architectures this repository publishes.
     *
     * <p>Mutates the mapped collection in place. Swapping the collection
     * instance would detach Hibernate's own set and make the dirty check look
     * like every element was removed.</p>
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

