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
 * ContainerRegistryMirrorFactory
 */
public class ContainerRegistryMirrorFactory extends HibernateFactory {

    private static final Logger LOG = LogManager.getLogger(ContainerRegistryMirrorFactory.class);

    private static final ContainerRegistryMirrorFactory INSTANCE = new ContainerRegistryMirrorFactory();

    private ContainerRegistryMirrorFactory() {
        super();
    }

    @Override
    protected Logger getLogger() {
        return LOG;
    }

    /**
     * Save a {@link ContainerRegistryMirror}.
     * @param mirror the mirror entry to save
     */
    public static void save(ContainerRegistryMirror mirror) {
        INSTANCE.saveObject(mirror);
    }

    /**
     * Delete a {@link ContainerRegistryMirror}.
     * @param mirror the mirror entry to delete
     */
    public static void delete(ContainerRegistryMirror mirror) {
        INSTANCE.removeObject(mirror);
    }

    /**
     * Lookup a {@link ContainerRegistryMirror} by id.
     * @param id the mirror entry id
     * @return the matching mirror entry, if any
     */
    public static Optional<ContainerRegistryMirror> lookupById(long id) {
        return Optional.ofNullable(getSession().find(ContainerRegistryMirror.class, id));
    }

    /**
     * Lookup a {@link ContainerRegistryMirror} by its unique (registry, repository, tag, arch) tuple.
     * @param registry the registry
     * @param repository the repository path, e.g. "suse/kea"
     * @param tag the tag
     * @param arch the OCI platform architecture, e.g. "amd64"
     * @return the matching mirror entry, if any
     */
    public static Optional<ContainerRegistryMirror> lookupByCoordinates(
            ContainerRegistry registry, String repository, String tag, String arch) {
        CriteriaBuilder builder = getSession().getCriteriaBuilder();
        CriteriaQuery<ContainerRegistryMirror> criteria = builder.createQuery(ContainerRegistryMirror.class);
        Root<ContainerRegistryMirror> root = criteria.from(ContainerRegistryMirror.class);
        criteria.where(builder.and(
                builder.equal(root.get("registry"), registry),
                builder.equal(root.get("repository"), repository),
                builder.equal(root.get("tag"), tag),
                builder.equal(root.get("arch"), arch)));
        return getSession().createQuery(criteria).uniqueResultOptional();
    }

    /**
     * List all {@link ContainerRegistryMirror} entries configured under a registry.
     * @param registry the registry
     * @return the mirror entries
     */
    public static List<ContainerRegistryMirror> listByRegistry(ContainerRegistry registry) {
        CriteriaBuilder builder = getSession().getCriteriaBuilder();
        CriteriaQuery<ContainerRegistryMirror> criteria = builder.createQuery(ContainerRegistryMirror.class);
        Root<ContainerRegistryMirror> root = criteria.from(ContainerRegistryMirror.class);
        criteria.where(builder.equal(root.get("registry"), registry));
        return getSession().createQuery(criteria).getResultList();
    }

    /**
     * List every {@link ContainerRegistryMirror} marked for inclusion in the nightly
     * default sync sweep.
     * @return the mirror entries with {@code auto_sync = true}
     */
    public static List<ContainerRegistryMirror> listAutoSync() {
        CriteriaBuilder builder = getSession().getCriteriaBuilder();
        CriteriaQuery<ContainerRegistryMirror> criteria = builder.createQuery(ContainerRegistryMirror.class);
        Root<ContainerRegistryMirror> root = criteria.from(ContainerRegistryMirror.class);
        criteria.where(builder.isTrue(root.get("autoSync")));
        return getSession().createQuery(criteria).getResultList();
    }
}
