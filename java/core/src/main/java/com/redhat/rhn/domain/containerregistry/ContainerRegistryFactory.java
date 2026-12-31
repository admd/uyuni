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
import com.redhat.rhn.domain.credentials.CredentialsFactory;
import com.redhat.rhn.domain.credentials.RegistryCredentials;

import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;

/**
 * ContainerRegistryFactory
 */
public class ContainerRegistryFactory extends HibernateFactory {

    private static final Logger LOG = LogManager.getLogger(ContainerRegistryFactory.class);

    private static final ContainerRegistryFactory INSTANCE = new ContainerRegistryFactory();
    public static final String USER_KEY = "username";
    public static final String PASS_KEY = "password";

    private ContainerRegistryFactory() {
        super();
    }

    @Override
    protected Logger getLogger() {
        return LOG;
    }

    /**
     * Save a {@link ContainerRegistry}.
     * @param registry the registry to save
     */
    public static void save(ContainerRegistry registry) {
        INSTANCE.saveObject(registry);
    }

    /**
     * Delete a {@link ContainerRegistry}, and every {@link ContainerRegistryImage} configured under it.
     * @param registry the registry to delete
     */
    public static void delete(ContainerRegistry registry) {
        ContainerRegistryImageFactory.listByRegistry(registry).forEach(ContainerRegistryImageFactory::delete);
        INSTANCE.removeObject(registry);
    }

    /**
     * Lookup a {@link ContainerRegistry} by id.
     * @param id the registry id
     * @return the matching registry, if any
     */
    public static Optional<ContainerRegistry> lookupById(long id) {
        return Optional.ofNullable(getSession().find(ContainerRegistry.class, id));
    }

    /**
     * Lookup a {@link ContainerRegistry} by its label.
     * @param label the label
     * @return the matching registry, if any
     */
    public static Optional<ContainerRegistry> lookupByLabel(String label) {
        CriteriaBuilder builder = getSession().getCriteriaBuilder();
        CriteriaQuery<ContainerRegistry> criteria = builder.createQuery(ContainerRegistry.class);
        Root<ContainerRegistry> root = criteria.from(ContainerRegistry.class);
        criteria.where(builder.equal(root.get("label"), label));
        return getSession().createQuery(criteria).uniqueResultOptional();
    }

    /**
     * Lookup the registry shipped with the product, if it has been seeded.
     * @return the default registry, if any
     */
    public static Optional<ContainerRegistry> lookupDefault() {
        CriteriaBuilder builder = getSession().getCriteriaBuilder();
        CriteriaQuery<ContainerRegistry> criteria = builder.createQuery(ContainerRegistry.class);
        Root<ContainerRegistry> root = criteria.from(ContainerRegistry.class);
        criteria.where(builder.isTrue(root.get("default")));
        return getSession().createQuery(criteria).uniqueResultOptional();
    }

    /**
     * List every {@link ContainerRegistry} on the server, across all organizations.
     * @return the registries
     */
    public static List<ContainerRegistry> listAll() {
        return getSession()
                .createQuery("SELECT r FROM ContainerRegistry r", ContainerRegistry.class)
                .getResultList();
    }

    /**
     * Create registry credentials from a parameter map if it contains a username.
     * @param params a map possibly containing "username"/"password" entries
     * @return new, persisted credentials, or null if no username was given
     */
    public static RegistryCredentials createCredentials(Map<String, String> params) {
        String user = params.get(USER_KEY);
        String password = params.get(PASS_KEY);

        if (StringUtils.isEmpty(user)) {
            return null;
        }

        RegistryCredentials creds = CredentialsFactory.createRegistryCredentials(user, password);
        CredentialsFactory.storeCredentials(creds);
        return creds;
    }
}
