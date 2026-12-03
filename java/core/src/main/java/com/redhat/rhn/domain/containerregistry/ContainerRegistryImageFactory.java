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

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;
import java.util.Optional;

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
     * Lookup a {@link ContainerRegistryImage} by id.
     * @param id the image entry id
     * @return the matching image entry, if any
     */
    public static Optional<ContainerRegistryImage> lookupById(long id) {
        return Optional.ofNullable(getSession().find(ContainerRegistryImage.class, id));
    }

    /**
     * Lookup a {@link ContainerRegistryImage} by its unique (repository, arch) pair.
     *
     * <p>The lookup spans every registry: all registries mirror into the same
     * local registry namespace, so the same repository and architecture cannot
     * be mirrored twice.</p>
     *
     * @param repository the repository path, e.g. "suse/kea"
     * @param arch the OCI platform architecture, e.g. "amd64"
     * @return the matching image entry, if any
     */
    public static Optional<ContainerRegistryImage> lookupByRepositoryAndArch(
            String repository, String arch) {
        CriteriaBuilder builder = getSession().getCriteriaBuilder();
        CriteriaQuery<ContainerRegistryImage> criteria = builder.createQuery(ContainerRegistryImage.class);
        Root<ContainerRegistryImage> root = criteria.from(ContainerRegistryImage.class);
        criteria.where(builder.and(
                builder.equal(root.get("repository"), repository),
                builder.equal(root.get("arch"), arch)));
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
     * List the local tags currently held by an image, besides its current one.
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

    /**
     * Delete all the recorded local tags of an image.
     * @param image the image
     */
    public static void deleteTags(ContainerRegistryImage image) {
        getSession()
                .createMutationQuery("DELETE FROM ContainerRegistryImageTag t WHERE t.id.imageId = :imageId")
                .setParameter("imageId", image.getId())
                .executeUpdate();
    }
}
