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
package com.redhat.rhn.frontend.xmlrpc.containerregistry;

import com.redhat.rhn.domain.containerregistry.ContainerRegistry;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryFactory;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryMirror;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryMirrorFactory;
import com.redhat.rhn.domain.user.User;
import com.redhat.rhn.frontend.xmlrpc.BaseHandler;
import com.redhat.rhn.frontend.xmlrpc.InvalidParameterException;
import com.redhat.rhn.frontend.xmlrpc.NoSuchContainerRegistryException;
import com.redhat.rhn.frontend.xmlrpc.NoSuchContainerRegistryMirrorException;
import com.redhat.rhn.frontend.xmlrpc.TaskomaticApiException;
import com.redhat.rhn.taskomatic.TaskomaticApi;

import com.suse.manager.api.ReadOnly;

import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * ContainerRegistryHandler
 * @apidoc.namespace containerregistry
 * @apidoc.doc Provides methods to access and modify container registries mirrored by Uyuni,
 * and the repositories mirrored from them.
 */
public class ContainerRegistryHandler extends BaseHandler {

    private final TaskomaticApi taskomaticApi;

    /**
     * Default constructor
     */
    public ContainerRegistryHandler() {
        this(new TaskomaticApi());
    }

    /**
     * Constructor allowing the {@link TaskomaticApi} instance to be set, for unit tests.
     * @param taskomaticApiIn the {@link TaskomaticApi}
     */
    public ContainerRegistryHandler(TaskomaticApi taskomaticApiIn) {
        taskomaticApi = taskomaticApiIn;
    }

    /**
     * Create a new container registry
     * @param loggedInUser the current User
     * @param label the label
     * @param uri the uri
     * @param credentials optional credentials
     * @return 1 on success
     *
     * @apidoc.doc Create a new container registry
     * @apidoc.param #session_key()
     * @apidoc.param #param("string", "label")
     * @apidoc.param #param("string", "uri")
     * @apidoc.param #struct_desc("credentials", "optional")
     *   #prop("string", "username")
     *   #prop("string", "password")
     * #struct_desc_end()
     * @apidoc.returntype #return_int_success()
     */
    public int create(User loggedInUser, String label, String uri, Map<String, String> credentials) {
        if (StringUtils.isEmpty(label)) {
            throw new InvalidParameterException("Label cannot be empty.");
        }
        else if (ContainerRegistryFactory.lookupByLabelAndOrg(label, loggedInUser.getOrg()).isPresent()) {
            throw new InvalidParameterException("Container registry already exists.");
        }
        if (StringUtils.isEmpty(uri)) {
            throw new InvalidParameterException("Uri cannot be empty.");
        }

        ContainerRegistry registry = new ContainerRegistry();
        registry.setLabel(label);
        registry.setUri(uri);
        registry.setOrg(loggedInUser.getOrg());

        if (credentials != null) {
            registry.setCreds(ContainerRegistryFactory.createCredentials(credentials));
        }
        ContainerRegistryFactory.save(registry);

        return 1;
    }

    /**
     * List all configured container registries visible for the logged in user
     * @param loggedInUser The current User
     * @return Array of ContainerRegistry Objects
     *
     * @apidoc.doc List available container registries
     * @apidoc.param #session_key()
     * @apidoc.returntype #return_array_begin() $ContainerRegistrySerializer #array_end()
     */
    @ReadOnly
    public List<ContainerRegistry> listRegistries(User loggedInUser) {
        return new ArrayList<>(ContainerRegistryFactory.listByOrg(loggedInUser.getOrg()));
    }

    /**
     * Get container registry details
     * @param loggedInUser The Current User
     * @param label the container registry label
     * @return ContainerRegistry Object
     *
     * @apidoc.doc Get details of a container registry
     * @apidoc.param #session_key()
     * @apidoc.param #param("string", "label")
     * @apidoc.returntype $ContainerRegistrySerializer
     */
    @ReadOnly
    public ContainerRegistry getDetails(User loggedInUser, String label) {
        return lookupRegistry(loggedInUser, label);
    }

    /**
     * Delete a container registry
     * @param loggedInUser The current User
     * @param label the container registry label
     * @return 1 on success
     *
     * @apidoc.doc Delete a container registry, and every repository mirrored from it
     * @apidoc.param #session_key()
     * @apidoc.param #param("string", "label")
     * @apidoc.returntype #return_int_success()
     */
    public int delete(User loggedInUser, String label) {
        ContainerRegistry registry = lookupRegistry(loggedInUser, label);
        ContainerRegistryFactory.delete(registry);
        return 1;
    }

    /**
     * Set details of a container registry
     * @param loggedInUser the current User
     * @param label the label
     * @param details A map containing the new details
     * @return 1 on success
     *
     * @apidoc.doc Set details of a container registry
     * @apidoc.param #session_key()
     * @apidoc.param #param("string", "label")
     * @apidoc.param
     *   #struct_desc("details", "container registry details")
     *     #prop("string", "uri")
     *     #prop_desc("string", "username", "pass empty string to unset credentials")
     *     #prop("string", "password")
     *   #struct_end()
     * @apidoc.returntype #return_int_success()
     */
    public int setDetails(User loggedInUser, String label, Map details) {
        Set<String> validKeys = new HashSet<>();
        validKeys.add("uri");
        validKeys.add("username");
        validKeys.add("password");
        validateMap(validKeys, details);

        ContainerRegistry registry = lookupRegistry(loggedInUser, label);

        if (details.containsKey("uri")) {
            registry.setUri((String) details.get("uri"));
        }
        if (details.containsKey("username")) {
            registry.setCreds(ContainerRegistryFactory.createCredentials(details));
        }
        ContainerRegistryFactory.save(registry);
        return 1;
    }

    /**
     * Trigger immediate synchronization of a container registry
     * @param loggedInUser the current User
     * @param label the container registry label
     * @return 1 on success
     *
     * @apidoc.doc Trigger immediate synchronization of all repositories currently mirrored
     * from a container registry. Marks them as included in the nightly default sync sweep
     * going forward.
     * @apidoc.param #session_key()
     * @apidoc.param #param("string", "label")
     * @apidoc.returntype #return_int_success()
     */
    public int syncNow(User loggedInUser, String label) {
        ContainerRegistry registry = lookupRegistry(loggedInUser, label);
        markMirrorsForSync(registry);
        try {
            taskomaticApi.scheduleSingleContainerRegistrySync(registry, loggedInUser);
        }
        catch (com.redhat.rhn.taskomatic.TaskomaticApiException e) {
            throw new TaskomaticApiException(e.getMessage());
        }
        return 1;
    }

    /**
     * Schedule periodic synchronization of a container registry
     * @param loggedInUser the current User
     * @param label the container registry label
     * @param cronExpr cron expression, if empty all periodic schedules will be disabled
     * @return 1 on success
     *
     * @apidoc.doc Schedule periodic synchronization of all repositories currently mirrored
     * from a container registry, marking them as included in the nightly default sync
     * sweep going forward. Repositories added to the registry afterwards are not picked up
     * retroactively; call this (or {@code syncNow}) again to include them.
     * @apidoc.param #session_key()
     * @apidoc.param #param("string", "label")
     * @apidoc.param #param_desc("string", "cronExpr",
     *      "cron expression, if empty all periodic schedules will be disabled")
     * @apidoc.returntype #return_int_success()
     */
    public int scheduleSync(User loggedInUser, String label, String cronExpr) {
        ContainerRegistry registry = lookupRegistry(loggedInUser, label);
        try {
            if (StringUtils.isEmpty(cronExpr)) {
                taskomaticApi.unscheduleContainerRegistrySync(registry, loggedInUser);
            }
            else {
                markMirrorsForSync(registry);
                taskomaticApi.scheduleContainerRegistrySync(registry, loggedInUser, cronExpr);
            }
            return 1;
        }
        catch (com.redhat.rhn.taskomatic.TaskomaticApiException e) {
            throw new TaskomaticApiException(e.getMessage());
        }
    }

    /**
     * Marks every repository currently mirrored from a container registry as included in
     * the nightly default sync sweep (and any explicit whole-registry sync), since the
     * sweep only ever touches mirrors explicitly opted in this way.
     * @param registry the container registry
     */
    private void markMirrorsForSync(ContainerRegistry registry) {
        for (ContainerRegistryMirror mirror : ContainerRegistryMirrorFactory.listByRegistry(registry)) {
            mirror.setAutoSync(true);
            ContainerRegistryMirrorFactory.save(mirror);
        }
    }

    /**
     * Returns the synchronization cron expression of a container registry
     * @param loggedInUser the current User
     * @param label the container registry label
     * @return cron expression, or an empty string if no periodic sync is scheduled
     *
     * @apidoc.doc Returns the synchronization cron expression of a container registry
     * @apidoc.param #session_key()
     * @apidoc.param #param("string", "label")
     * @apidoc.returntype #param_desc("string", "cronExpr", "cron expression")
     */
    @ReadOnly
    public String getSyncSchedule(User loggedInUser, String label) {
        ContainerRegistry registry = lookupRegistry(loggedInUser, label);
        try {
            String cronExpr = taskomaticApi.getContainerRegistrySyncSchedule(registry, loggedInUser);
            return StringUtils.isEmpty(cronExpr) ? "" : cronExpr;
        }
        catch (com.redhat.rhn.taskomatic.TaskomaticApiException e) {
            throw new TaskomaticApiException(e.getMessage());
        }
    }

    /**
     * Add a repository/tag/architecture to mirror from a container registry
     * @param loggedInUser the current User
     * @param label the container registry label
     * @param repository the repository path, e.g. "suse/kea"
     * @param tag the tag to mirror
     * @param arch the OCI platform architecture, e.g. "amd64"
     * @return 1 on success
     *
     * @apidoc.doc Add a repository/tag/architecture to mirror from a container registry.
     * It is synced on the next scheduled or on-demand sync.
     * @apidoc.param #session_key()
     * @apidoc.param #param("string", "label")
     * @apidoc.param #param("string", "repository")
     * @apidoc.param #param("string", "tag")
     * @apidoc.param #param("string", "arch")
     * @apidoc.returntype #return_int_success()
     */
    public int addMirror(User loggedInUser, String label, String repository, String tag, String arch) {
        ContainerRegistry registry = lookupRegistry(loggedInUser, label);

        if (StringUtils.isEmpty(repository) || StringUtils.isEmpty(tag) || StringUtils.isEmpty(arch)) {
            throw new InvalidParameterException("Repository, tag and arch cannot be empty.");
        }
        if (ContainerRegistryMirrorFactory.lookupByCoordinates(registry, repository, tag, arch).isPresent()) {
            throw new InvalidParameterException("This repository/tag/arch is already mirrored.");
        }

        ContainerRegistryMirror mirror = new ContainerRegistryMirror();
        mirror.setRegistry(registry);
        mirror.setRepository(repository);
        mirror.setTag(tag);
        mirror.setArch(arch);
        ContainerRegistryMirrorFactory.save(mirror);

        return 1;
    }

    /**
     * List repositories mirrored from a container registry
     * @param loggedInUser the current User
     * @param label the container registry label
     * @return Array of ContainerRegistryMirror Objects
     *
     * @apidoc.doc List the repositories mirrored from a container registry
     * @apidoc.param #session_key()
     * @apidoc.param #param("string", "label")
     * @apidoc.returntype #return_array_begin() $ContainerRegistryMirrorSerializer #array_end()
     */
    @ReadOnly
    public List<ContainerRegistryMirror> listMirrors(User loggedInUser, String label) {
        ContainerRegistry registry = lookupRegistry(loggedInUser, label);
        return ContainerRegistryMirrorFactory.listByRegistry(registry);
    }

    /**
     * Remove a mirrored repository/tag/architecture
     * @param loggedInUser the current User
     * @param label the container registry label
     * @param repository the repository path
     * @param tag the tag
     * @param arch the OCI platform architecture
     * @return 1 on success
     *
     * @apidoc.doc Stop mirroring a repository/tag/architecture. Any content already synced
     * locally is left in place.
     * @apidoc.param #session_key()
     * @apidoc.param #param("string", "label")
     * @apidoc.param #param("string", "repository")
     * @apidoc.param #param("string", "tag")
     * @apidoc.param #param("string", "arch")
     * @apidoc.returntype #return_int_success()
     */
    public int removeMirror(User loggedInUser, String label, String repository, String tag, String arch) {
        ContainerRegistry registry = lookupRegistry(loggedInUser, label);
        ContainerRegistryMirror mirror = ContainerRegistryMirrorFactory
                .lookupByCoordinates(registry, repository, tag, arch)
                .orElseThrow(NoSuchContainerRegistryMirrorException::new);
        ContainerRegistryMirrorFactory.delete(mirror);
        return 1;
    }

    private ContainerRegistry lookupRegistry(User loggedInUser, String label) {
        if (StringUtils.isEmpty(label)) {
            throw new InvalidParameterException("Label cannot be empty.");
        }
        Optional<ContainerRegistry> registry = ContainerRegistryFactory.lookupByLabelAndOrg(label,
                loggedInUser.getOrg());
        if (!registry.isPresent()) {
            throw new NoSuchContainerRegistryException(label);
        }
        return registry.get();
    }
}
