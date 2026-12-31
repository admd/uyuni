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

import com.redhat.rhn.common.hibernate.HibernateFactory;

import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;

/**
 * ContainerRegistryImageFactory
 */
public class ContainerRegistryImageFactory extends HibernateFactory {

    private static final Logger LOG = LogManager.getLogger(ContainerRegistryImageFactory.class);

    private static final ContainerRegistryImageFactory INSTANCE = new ContainerRegistryImageFactory();

    private ContainerRegistryImageFactory() {
        super();
    }

    @Override
    protected Logger getLogger() {
        return LOG;
    }

    /**
     * Save a {@link ContainerRegistryImage}.
     * @param image the image entry to save
     */
    public static void save(ContainerRegistryImage image) {
        INSTANCE.saveObject(image);
    }

    /**
     * Delete a {@link ContainerRegistryImage}.
     * @param image the image entry to delete
     */
    public static void delete(ContainerRegistryImage image) {
        INSTANCE.removeObject(image);
    }

    /**
     * Validate and save a new {@link ContainerRegistryImage}.
     *
     * @param registry the registry to mirror from
     * @param repository the repository path
     * @param tag the starting tag
     * @param arches the architectures to publish
     * @param trackLatest whether to follow newer tags of the series, null for true
     * @param tagPattern the pattern of the tags to follow, derived from the tag when empty
     * @param keepPreviousCount previous tags to keep, null or negative for the global default
     * @return the saved image
     * @throws IllegalArgumentException if the tag pattern is not a valid regex
     */
    public static ContainerRegistryImage create(ContainerRegistry registry, String repository, String tag,
            Collection<String> arches, Boolean trackLatest, String tagPattern, Integer keepPreviousCount) {
        boolean track = trackLatest == null || trackLatest;
        String pattern = null;
        if (track) {
            pattern = StringUtils.isEmpty(tagPattern) ? ContainerRegistryImage.tagPatternFor(tag) : tagPattern;
            // a tag without a numeric series (e.g. "latest") cannot be tracked, so it is pinned
            track = pattern != null;
        }
        if (track) {
            try {
                Pattern.compile(pattern);
            }
            catch (PatternSyntaxException e) {
                throw new IllegalArgumentException("Invalid tag pattern: " + e.getMessage(), e);
            }
        }

        ContainerRegistryImage image = new ContainerRegistryImage();
        image.setRegistry(registry);
        image.setRepository(repository);
        image.setTag(tag);
        image.setArches(new HashSet<>(arches));
        image.setTrackLatest(track);
        image.setTagPattern(pattern);
        image.setKeepPreviousCount(track && keepPreviousCount != null && keepPreviousCount >= 0 ?
                keepPreviousCount : null);
        save(image);
        return image;
    }

    /**
     * Lookup a {@link ContainerRegistryImage} by id.
     * @param id the image entry id
     * @return the matching image entry, if any
     */
    public static Optional<ContainerRegistryImage> lookupById(long id) {
        return Optional.ofNullable(getSession().find(ContainerRegistryImage.class, id));
    }

    /**
     * Lookup a {@link ContainerRegistryImage} by its repository path, across all registries
     * since they mirror into one local namespace.
     *
     * @param repository the repository path, e.g. "suse/kea"
     * @return the matching image entry, if any
     */
    public static Optional<ContainerRegistryImage> lookupByRepository(String repository) {
        CriteriaBuilder builder = getSession().getCriteriaBuilder();
        CriteriaQuery<ContainerRegistryImage> criteria = builder.createQuery(ContainerRegistryImage.class);
        Root<ContainerRegistryImage> root = criteria.from(ContainerRegistryImage.class);
        criteria.where(builder.equal(root.get("repository"), repository));
        return getSession().createQuery(criteria).uniqueResultOptional();
    }

    /**
     * List all {@link ContainerRegistryImage} entries configured under a registry.
     * @param registry the registry
     * @return the image entries
     */
    public static List<ContainerRegistryImage> listByRegistry(ContainerRegistry registry) {
        CriteriaBuilder builder = getSession().getCriteriaBuilder();
        CriteriaQuery<ContainerRegistryImage> criteria = builder.createQuery(ContainerRegistryImage.class);
        Root<ContainerRegistryImage> root = criteria.from(ContainerRegistryImage.class);
        criteria.where(builder.equal(root.get("registry"), registry));
        return getSession().createQuery(criteria).getResultList();
    }

    /**
     * List every {@link ContainerRegistryImage} marked for inclusion in the nightly
     * default sync sweep.
     * @return the image entries with {@code auto_sync = true}
     */
    public static List<ContainerRegistryImage> listAutoSync() {
        CriteriaBuilder builder = getSession().getCriteriaBuilder();
        CriteriaQuery<ContainerRegistryImage> criteria = builder.createQuery(ContainerRegistryImage.class);
        Root<ContainerRegistryImage> root = criteria.from(ContainerRegistryImage.class);
        criteria.where(builder.isTrue(root.get("autoSync")));
        return getSession().createQuery(criteria).getResultList();
    }

    /**
     * List the local tags currently held by an image, for every architecture.
     * @param image the image
     * @return the tag entries
     */
    public static List<ContainerRegistryImageTag> listTags(ContainerRegistryImage image) {
        return getSession()
                .createQuery(
                        "SELECT t FROM ContainerRegistryImageTag t WHERE t.id.imageId = :imageId",
                        ContainerRegistryImageTag.class)
                .setParameter("imageId", image.getId())
                .getResultList();
    }
}
