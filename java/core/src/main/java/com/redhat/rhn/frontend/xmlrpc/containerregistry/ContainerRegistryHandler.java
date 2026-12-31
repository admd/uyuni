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
import com.redhat.rhn.domain.containerregistry.ContainerRegistryImage;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryImageFactory;
import com.redhat.rhn.domain.user.User;
import com.redhat.rhn.frontend.xmlrpc.BaseHandler;
import com.redhat.rhn.frontend.xmlrpc.InvalidParameterException;
import com.redhat.rhn.frontend.xmlrpc.NoSuchContainerRegistryException;
import com.redhat.rhn.frontend.xmlrpc.NoSuchContainerRegistryImageException;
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
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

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
        else if (ContainerRegistryFactory.lookupByLabel(label).isPresent()) {
            throw new InvalidParameterException("Container registry already exists.");
        }
        if (StringUtils.isEmpty(uri)) {
            throw new InvalidParameterException("Uri cannot be empty.");
        }

        ContainerRegistry registry = new ContainerRegistry();
        registry.setLabel(label);
        registry.setUri(uri);

        if (credentials != null) {
            registry.setCreds(ContainerRegistryFactory.createCredentials(credentials));
        }
        ContainerRegistryFactory.save(registry);

        return 1;
    }

    /**
     * List all configured container registries
     * @param loggedInUser The current User
     * @return Array of ContainerRegistry Objects
     *
     * @apidoc.doc List available container registries
     * @apidoc.param #session_key()
     * @apidoc.returntype #return_array_begin() $ContainerRegistrySerializer #array_end()
     */
    @ReadOnly
    public List<ContainerRegistry> listRegistries(User loggedInUser) {
        return new ArrayList<>(ContainerRegistryFactory.listAll());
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
        if (registry.isDefault()) {
            throw new InvalidParameterException(
                    "The default container registry cannot be deleted.");
        }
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
     * @apidoc.doc Trigger immediate synchronization of the images of a container registry
     * that are enrolled in automatic synchronization. Images are enrolled when they are
     * added, or by explicitly enabling automatic synchronization on them; syncNow itself
     * does not enroll anything.
     * @apidoc.param #session_key()
     * @apidoc.param #param("string", "label")
     * @apidoc.returntype #return_int_success()
     */
    public int syncNow(User loggedInUser, String label) {
        ContainerRegistry registry = lookupRegistry(loggedInUser, label);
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
     * @apidoc.doc Schedule periodic synchronization of the images of a container registry
     * that are enrolled in automatic synchronization. Images are enrolled when they are
     * added, or by explicitly enabling automatic synchronization on them; scheduling does
     * not enroll anything.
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
                taskomaticApi.scheduleContainerRegistrySync(registry, loggedInUser, cronExpr);
            }
            return 1;
        }
        catch (com.redhat.rhn.taskomatic.TaskomaticApiException e) {
            throw new TaskomaticApiException(e.getMessage());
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
     * Add a repository/architecture to mirror from a container registry
     * @param loggedInUser the current User
     * @param label the container registry label
     * @param repository the repository path, e.g. "suse/kea"
     * @param tag the tag to mirror
     * @param arches the OCI platform architectures to publish, e.g. ["amd64"]
     * @param trackLatest whether to follow newer tags of the same series; when false the
     *                    given tag is mirrored as it is
     * @param tagPattern pattern selecting the tags to follow, derived from the tag when
     *                   empty
     * @param keepPreviousCount how many previous tags to keep locally besides the current
     *                          one, -1 to use the global default
     * @return 1 on success
     *
     * @apidoc.doc Add a repository to mirror from a container registry, publishing the
     * given architectures. It is synced on the next scheduled or on-demand sync.
     * @apidoc.param #session_key()
     * @apidoc.param #param("string", "label")
     * @apidoc.param #param("string", "repository")
     * @apidoc.param #param("string", "tag")
     * @apidoc.param #param("array", "arches")
     * @apidoc.param #param_desc("boolean", "trackLatest",
     *      "follow newer tags of the same series, defaults to true")
     * @apidoc.param #param_desc("string", "tagPattern",
     *      "pattern selecting the tags to follow, derived from the tag when empty")
     * @apidoc.param #param_desc("int", "keepPreviousCount",
     *      "previous tags to keep locally, -1 for the global default")
     * @apidoc.returntype #return_int_success()
     */
    public int addImage(User loggedInUser, String label, String repository, String tag,
            List<String> arches, Boolean trackLatest, String tagPattern,
            Integer keepPreviousCount) {
        return addImageInternal(loggedInUser, label, repository, tag, arches, trackLatest,
                tagPattern, keepPreviousCount);
    }

    /**
     * Add a repository to mirror, following newer tags of the tag's series with the
     * default settings.
     *
     * @param loggedInUser the current User
     * @param label the container registry label
     * @param repository the repository path, e.g. "suse/kea"
     * @param tag the starting tag
     * @param arches the OCI platform architectures to publish, e.g. ["amd64"]
     * @return 1 on success
     *
     * @apidoc.doc Add a repository to mirror from a container registry, following newer
     * tags of the same series. It is synced on the next scheduled or on-demand sync.
     * @apidoc.param #session_key()
     * @apidoc.param #param("string", "label")
     * @apidoc.param #param("string", "repository")
     * @apidoc.param #param("string", "tag")
     * @apidoc.param #param("array", "arches")
     * @apidoc.returntype #return_int_success()
     */
    public int addImage(User loggedInUser, String label, String repository, String tag,
            List<String> arches) {
        return addImageInternal(loggedInUser, label, repository, tag, arches, null, null, null);
    }

    private int addImageInternal(User loggedInUser, String label, String repository, String tag,
            List<String> arches, Boolean trackLatest, String tagPattern,
            Integer keepPreviousCount) {
        ContainerRegistry registry = lookupRegistry(loggedInUser, label);

        if (StringUtils.isEmpty(repository) || StringUtils.isEmpty(tag) ||
                arches == null || arches.isEmpty()) {
            throw new InvalidParameterException("Repository, tag and architectures cannot be empty.");
        }

        Optional<ContainerRegistryImage> existing =
                ContainerRegistryImageFactory.lookupByRepository(repository);
        if (existing.isPresent()) {
            throw new InvalidParameterException(
                    "This repository is already mirrored from registry '" +
                    existing.get().getRegistry().getLabel() + "'.");
        }

        boolean track = trackLatest == null || trackLatest;
        String pattern = StringUtils.isEmpty(tagPattern) ?
                ContainerRegistryImage.tagPatternFor(tag, track) : tagPattern;
        // A tag with no numeric series (e.g. "latest") cannot be tracked. It is
        // mirrored as it is, which means pinned: tracking it without a pattern is
        // rejected by the database.
        if (pattern == null) {
            track = false;
        }
        if (track) {
            try {
                Pattern.compile(pattern);
            }
            catch (PatternSyntaxException e) {
                throw new InvalidParameterException("Invalid tag pattern: " + e.getMessage());
            }
        }

        ContainerRegistryImage image = new ContainerRegistryImage();
        image.setRegistry(registry);
        image.setRepository(repository);
        image.setTag(tag);
        image.setArches(new HashSet<>(arches));
        image.setTrackLatest(track);
        image.setTagPattern(pattern);
        // A pinned image has no window to keep, so a supplied count would
        // contradict the pinned state and is ignored.
        image.setKeepPreviousCount(
                !track || keepPreviousCount == null || keepPreviousCount < 0 ?
                        null : keepPreviousCount);
        ContainerRegistryImageFactory.save(image);

        return 1;
    }

    /**
     * List repositories mirrored from a container registry
     * @param loggedInUser the current User
     * @param label the container registry label
     * @return Array of ContainerRegistryImage Objects
     *
     * @apidoc.doc List the repositories mirrored from a container registry
     * @apidoc.param #session_key()
     * @apidoc.param #param("string", "label")
     * @apidoc.returntype #return_array_begin() $ContainerRegistryImageSerializer #array_end()
     */
    @ReadOnly
    public List<ContainerRegistryImage> listImages(User loggedInUser, String label) {
        ContainerRegistry registry = lookupRegistry(loggedInUser, label);
        return ContainerRegistryImageFactory.listByRegistry(registry);
    }

    /**
     * Remove a mirrored repository
     * @param loggedInUser the current User
     * @param label the container registry label
     * @param repository the repository path
     * @return 1 on success
     *
     * @apidoc.doc Stop mirroring a repository, for every architecture. Any content
     * already synced locally is left in place.
     * @apidoc.param #session_key()
     * @apidoc.param #param("string", "label")
     * @apidoc.param #param("string", "repository")
     * @apidoc.returntype #return_int_success()
     */
    public int removeImage(User loggedInUser, String label, String repository) {
        lookupRegistry(loggedInUser, label);
        ContainerRegistryImage image = ContainerRegistryImageFactory
                .lookupByRepository(repository)
                .orElseThrow(NoSuchContainerRegistryImageException::new);
        ContainerRegistryImageFactory.delete(image);
        return 1;
    }

    private ContainerRegistry lookupRegistry(User loggedInUser, String label) {
        if (StringUtils.isEmpty(label)) {
            throw new InvalidParameterException("Label cannot be empty.");
        }
        Optional<ContainerRegistry> registry = ContainerRegistryFactory.lookupByLabel(label);
        if (!registry.isPresent()) {
            throw new NoSuchContainerRegistryException(label);
        }
        return registry.get();
    }
}
