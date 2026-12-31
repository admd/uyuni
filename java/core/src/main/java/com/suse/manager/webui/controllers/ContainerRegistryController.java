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
package com.suse.manager.webui.controllers;

import static com.suse.manager.webui.utils.SparkApplicationHelper.json;
import static com.suse.manager.webui.utils.SparkApplicationHelper.result;
import static com.suse.manager.webui.utils.SparkApplicationHelper.withCsrfToken;
import static com.suse.manager.webui.utils.SparkApplicationHelper.withProductAdmin;
import static com.suse.manager.webui.utils.SparkApplicationHelper.withUserPreferences;
import static spark.Spark.get;
import static spark.Spark.post;

import com.redhat.rhn.domain.containerregistry.ContainerRegistry;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryFactory;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryImage;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryImageFactory;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryImageTag;
import com.redhat.rhn.domain.user.User;
import com.redhat.rhn.taskomatic.TaskomaticApi;
import com.redhat.rhn.taskomatic.TaskomaticApiException;

import com.suse.manager.webui.errors.NotFoundException;
import com.suse.manager.webui.utils.gson.ContainerRegistryCreateRequest;
import com.suse.manager.webui.utils.gson.ContainerRegistryImageRequest;
import com.suse.manager.webui.utils.gson.ResultJson;
import com.suse.utils.Json;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;

import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpStatus;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import spark.ModelAndView;
import spark.Request;
import spark.Response;
import spark.Spark;
import spark.template.jade.JadeTemplateEngine;

/**
 * Spark controller class for container registry mirroring pages and API endpoints.
 */
public class ContainerRegistryController {

    private static final Gson GSON = Json.GSON;
    private static final Logger LOG = LogManager.getLogger(ContainerRegistryController.class);

    private ContainerRegistryController() { }

    /**
     * Invoked from Router. Initialize routes for container registry mirroring pages and API endpoints.
     *
     * @param jade the Jade engine to use to render the pages
     */
    public static void initRoutes(JadeTemplateEngine jade) {
        get("/manager/admin/setup/containerregistry",
                withUserPreferences(withCsrfToken(withProductAdmin(ContainerRegistryController::listView))), jade);
        get("/manager/admin/setup/containerregistry/create",
                withCsrfToken(withProductAdmin(ContainerRegistryController::createView)), jade);
        get("/manager/admin/setup/containerregistry/edit/:id",
                withCsrfToken(withProductAdmin(ContainerRegistryController::editView)), jade);
        get("/manager/admin/setup/containerregistry/view/:id",
                withCsrfToken(withProductAdmin(ContainerRegistryController::detailView)), jade);

        get("/manager/api/admin/containerregistry", withProductAdmin(ContainerRegistryController::list));
        get("/manager/api/admin/containerregistry/:id", withProductAdmin(ContainerRegistryController::getSingle));
        post("/manager/api/admin/containerregistry/create", withProductAdmin(ContainerRegistryController::create));
        post("/manager/api/admin/containerregistry/update/:id",
                withProductAdmin(ContainerRegistryController::update));
        post("/manager/api/admin/containerregistry/delete", withProductAdmin(ContainerRegistryController::delete));

        get("/manager/api/admin/containerregistry/:id/images",
                withProductAdmin(ContainerRegistryController::listImages));
        post("/manager/api/admin/containerregistry/:id/images/add",
                withProductAdmin(ContainerRegistryController::addImage));
        post("/manager/api/admin/containerregistry/:id/images/remove",
                withProductAdmin(ContainerRegistryController::removeImage));
        post("/manager/api/admin/containerregistry/:id/images/sync",
                withProductAdmin(ContainerRegistryController::syncImages));
        post("/manager/api/admin/containerregistry/:id/images/auto-sync/:imageId",
                withProductAdmin(ContainerRegistryController::setImageAutoSync));
    }

    /**
     * Returns a view to list container registries
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the model and view
     */
    public static ModelAndView listView(Request req, Response res, User user) {
        return new ModelAndView(new HashMap<>(), "templates/containerregistry/list.jade");
    }

    /**
     * Returns a view to display the create form
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the model and view
     */
    public static ModelAndView createView(Request req, Response res, User user) {
        return new ModelAndView(new HashMap<>(), "templates/containerregistry/edit.jade");
    }

    /**
     * Returns a view to display the edit form
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the model and view
     */
    public static ModelAndView editView(Request req, Response res, User user) {
        Long registryId = parseId(req);
        lookupRegistry(registryId, user);

        Map<String, Object> data = new HashMap<>();
        data.put("registry_id", registryId);
        return new ModelAndView(data, "templates/containerregistry/edit.jade");
    }

    /**
     * Returns a view to display a registry's details and mirrored repositories
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the model and view
     */
    public static ModelAndView detailView(Request req, Response res, User user) {
        Long registryId = parseId(req);
        lookupRegistry(registryId, user);

        Map<String, Object> data = new HashMap<>();
        data.put("registry_id", registryId);
        return new ModelAndView(data, "templates/containerregistry/view.jade");
    }

    /**
     * Processes a GET request to list all container registries
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the result JSON object
     */
    public static Object list(Request req, Response res, User user) {
        List<JsonObject> registries = ContainerRegistryFactory.listAll().stream()
                .map(ContainerRegistryController::toJson)
                .collect(Collectors.toList());
        return json(res, registries, new TypeToken<>() { });
    }

    /**
     * Processes a GET request to get a single container registry
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the result JSON object
     */
    public static Object getSingle(Request req, Response res, User user) {
        ContainerRegistry registry = lookupRegistry(parseId(req), user);

        JsonObject json = toJson(registry);
        if (registry.getCreds() != null) {
            json.addProperty("username", registry.getCreds().getUsername());
            json.addProperty("password", registry.getCreds().getPassword());
        }
        return result(res, ResultJson.success(json), new TypeToken<>() { });
    }

    /**
     * Processes a POST request to create a new container registry
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the result JSON object
     */
    public static Object create(Request req, Response res, User user) {
        ContainerRegistryCreateRequest createRequest = parseCreateRequest(req);

        if (StringUtils.isEmpty(createRequest.getLabel()) || StringUtils.isEmpty(createRequest.getUri())) {
            return result(res, ResultJson.error("label_and_uri_required"), new TypeToken<>() { });
        }
        if (ContainerRegistryFactory.lookupByLabel(createRequest.getLabel()).isPresent()) {
            return result(res, ResultJson.error("label_exists"), new TypeToken<>() { });
        }

        ContainerRegistry registry = new ContainerRegistry();
        registry.setLabel(createRequest.getLabel());
        registry.setUri(createRequest.getUri());
        setRegistryCredentials(registry, createRequest);

        ContainerRegistryFactory.save(registry);

        return result(res, ResultJson.success(), new TypeToken<>() { });
    }

    /**
     * Processes a POST request to update an existing container registry
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the result JSON object
     */
    public static Object update(Request req, Response res, User user) {
        ContainerRegistry registry = lookupRegistry(parseId(req), user);
        ContainerRegistryCreateRequest updateRequest = parseCreateRequest(req);

        if (StringUtils.isEmpty(updateRequest.getUri())) {
            return result(res, ResultJson.error("uri_required"), new TypeToken<>() { });
        }

        registry.setUri(updateRequest.getUri());
        setRegistryCredentials(registry, updateRequest);
        ContainerRegistryFactory.save(registry);

        return result(res, ResultJson.success(), new TypeToken<>() { });
    }

    /**
     * Processes a POST request to delete a list of container registries
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the result JSON object
     */
    public static Object delete(Request req, Response res, User user) {
        List<Long> ids;
        try {
            ids = Arrays.asList(GSON.fromJson(req.body(), Long[].class));
        }
        catch (JsonParseException e) {
            throw Spark.halt(HttpStatus.SC_BAD_REQUEST);
        }

        List<ContainerRegistry> registries = ids.stream()
                .map(ContainerRegistryFactory::lookupById)
                .filter(Optional::isPresent)
                .map(Optional::get)
                .collect(Collectors.toList());
        if (registries.size() < ids.size()) {
            return result(res, ResultJson.error("not_found"), new TypeToken<>() { });
        }
        if (registries.stream().anyMatch(ContainerRegistry::isDefault)) {
            return result(res, ResultJson.error("registry_is_default"), new TypeToken<>() { });
        }

        registries.forEach(ContainerRegistryFactory::delete);
        return result(res, ResultJson.success(registries.size()), new TypeToken<>() { });
    }

    /**
     * Processes a GET request to list the repositories mirrored from a container registry
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the result JSON object
     */
    public static Object listImages(Request req, Response res, User user) {
        ContainerRegistry registry = lookupRegistry(parseId(req), user);
        List<JsonObject> images = ContainerRegistryImageFactory.listByRegistry(registry).stream()
                .map(ContainerRegistryController::toJson)
                .collect(Collectors.toList());
        return json(res, images, new TypeToken<>() { });
    }

    /**
     * Processes a POST request to add a repository to mirror from a container registry
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the result JSON object
     */
    public static Object addImage(Request req, Response res, User user) {
        ContainerRegistry registry = lookupRegistry(parseId(req), user);
        ContainerRegistryImageRequest imageRequest = parseImageRequest(req);

        if (StringUtils.isEmpty(imageRequest.getRepository()) || StringUtils.isEmpty(imageRequest.getTag()) ||
                imageRequest.getArches() == null || imageRequest.getArches().isEmpty()) {
            return result(res, ResultJson.error("repository_tag_arch_required"), new TypeToken<>() { });
        }
        Optional<ContainerRegistryImage> existing = ContainerRegistryImageFactory
                .lookupByRepository(imageRequest.getRepository());
        if (existing.isPresent()) {
            return result(res, ResultJson.error("image_exists", existing.get().getRegistry().getLabel()),
                    new TypeToken<>() { });
        }

        boolean trackLatest = imageRequest.getTrackLatest() == null || imageRequest.getTrackLatest();
        String tagPattern = StringUtils.isEmpty(imageRequest.getTagPattern()) ?
                ContainerRegistryImage.tagPatternFor(imageRequest.getTag(), trackLatest) :
                imageRequest.getTagPattern();
        // A tag with no numeric series (e.g. "latest") cannot be tracked. It is
        // mirrored as it is, which means pinned: tracking it without a pattern is
        // rejected by the database and would leave the request failing.
        if (tagPattern == null) {
            trackLatest = false;
        }

        ContainerRegistryImage image = new ContainerRegistryImage();
        image.setRegistry(registry);
        image.setRepository(imageRequest.getRepository());
        image.setTag(imageRequest.getTag());
        image.setArches(new HashSet<>(imageRequest.getArches()));
        image.setTrackLatest(trackLatest);
        image.setTagPattern(tagPattern);
        // A pinned image has no window to keep, so a posted count would contradict
        // the pinned state and is ignored rather than rejected.
        Integer keepPreviousCount = imageRequest.getKeepPreviousCount();
        image.setKeepPreviousCount(
                !trackLatest || keepPreviousCount == null || keepPreviousCount < 0 ?
                        null : keepPreviousCount);
        ContainerRegistryImageFactory.save(image);

        return result(res, ResultJson.success(toJson(image)), new TypeToken<>() { });
    }

    /**
     * Processes a POST request to stop mirroring a repository
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the result JSON object
     */
    public static Object removeImage(Request req, Response res, User user) {
        lookupRegistry(parseId(req), user);
        ContainerRegistryImageRequest imageRequest = parseImageRequest(req);

        Optional<ContainerRegistryImage> image = ContainerRegistryImageFactory
                .lookupByRepository(imageRequest.getRepository());
        if (image.isEmpty()) {
            return result(res, ResultJson.error("not_found"), new TypeToken<>() { });
        }

        ContainerRegistryImageFactory.delete(image.get());
        return result(res, ResultJson.success(), new TypeToken<>() { });
    }

    /**
     * Processes a POST request to trigger an immediate synchronization of specific mirrored
     * repositories. This also enrolls them in the nightly default sync sweep.
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the result JSON object
     */
    public static Object syncImages(Request req, Response res, User user) {
        ContainerRegistry registry = lookupRegistry(parseId(req), user);

        List<Long> ids;
        try {
            ids = Arrays.asList(GSON.fromJson(req.body(), Long[].class));
        }
        catch (JsonParseException e) {
            throw Spark.halt(HttpStatus.SC_BAD_REQUEST);
        }

        List<ContainerRegistryImage> images = ids.stream()
                .map(ContainerRegistryImageFactory::lookupById)
                .filter(Optional::isPresent)
                .map(Optional::get)
                .filter(image -> image.getRegistry().getId().equals(registry.getId()))
                .collect(Collectors.toList());
        if (images.size() < ids.size()) {
            return result(res, ResultJson.error("not_found"), new TypeToken<>() { });
        }

        // A manual sync of a specific selection means "keep this current", so it
        // enrolls those images. Registry-level syncs deliberately do not.
        images.forEach(image -> {
            image.setAutoSync(true);
            ContainerRegistryImageFactory.save(image);
        });

        try {
            new TaskomaticApi().scheduleContainerRegistryImagesSync(images, user);
        }
        catch (TaskomaticApiException e) {
            LOG.error("Unable to schedule container registry image sync", e);
            return result(res, ResultJson.error(e.getMessage()), new TypeToken<>() { });
        }
        return result(res, ResultJson.success(), new TypeToken<>() { });
    }

    /**
     * Processes a POST request to enroll a mirrored repository in, or remove it from,
     * the nightly default sync sweep.
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the result JSON object
     */
    public static Object setImageAutoSync(Request req, Response res, User user) {
        ContainerRegistry registry = lookupRegistry(parseId(req), user);

        long imageId;
        try {
            imageId = Long.parseLong(req.params("imageId"));
        }
        catch (NumberFormatException e) {
            throw Spark.halt(HttpStatus.SC_BAD_REQUEST);
        }

        Optional<ContainerRegistryImage> image = ContainerRegistryImageFactory.lookupById(imageId)
                .filter(found -> found.getRegistry().getId().equals(registry.getId()));
        if (image.isEmpty()) {
            return result(res, ResultJson.error("not_found"), new TypeToken<>() { });
        }

        Boolean autoSync;
        try {
            autoSync = GSON.fromJson(req.body(), Boolean.class);
        }
        catch (JsonParseException e) {
            throw Spark.halt(HttpStatus.SC_BAD_REQUEST);
        }
        if (autoSync == null) {
            throw Spark.halt(HttpStatus.SC_BAD_REQUEST);
        }

        ContainerRegistryImage found = image.get();
        found.setAutoSync(autoSync);
        ContainerRegistryImageFactory.save(found);
        return result(res, ResultJson.success(toJson(found)), new TypeToken<>() { });
    }

    private static Long parseId(Request req) {
        try {
            return Long.parseLong(req.params("id"));
        }
        catch (NumberFormatException e) {
            throw new NotFoundException();
        }
    }

    private static ContainerRegistry lookupRegistry(Long id, User user) {
        return ContainerRegistryFactory.lookupById(id)
                .orElseThrow(NotFoundException::new);
    }

    private static ContainerRegistryCreateRequest parseCreateRequest(Request req) {
        try {
            return GSON.fromJson(req.body(), ContainerRegistryCreateRequest.class);
        }
        catch (JsonParseException e) {
            throw Spark.halt(HttpStatus.SC_BAD_REQUEST);
        }
    }

    private static ContainerRegistryImageRequest parseImageRequest(Request req) {
        try {
            return GSON.fromJson(req.body(), ContainerRegistryImageRequest.class);
        }
        catch (JsonParseException e) {
            throw Spark.halt(HttpStatus.SC_BAD_REQUEST);
        }
    }

    private static void setRegistryCredentials(ContainerRegistry registry, ContainerRegistryCreateRequest request) {
        if (request.isUseCredentials()) {
            Map<String, String> params = new HashMap<>();
            params.put(ContainerRegistryFactory.USER_KEY, request.getUsername());
            params.put(ContainerRegistryFactory.PASS_KEY, request.getPassword());
            registry.setCreds(ContainerRegistryFactory.createCredentials(params));
        }
        else {
            registry.setCreds(null);
        }
    }

    private static JsonObject toJson(ContainerRegistry registry) {
        JsonObject json = new JsonObject();
        json.addProperty("id", registry.getId());
        json.addProperty("label", registry.getLabel());
        json.addProperty("uri", registry.getUri());
        json.addProperty("isDefault", registry.isDefault());
        json.addProperty("hasCredentials", registry.getCreds() != null);
        json.addProperty("imageCount", ContainerRegistryImageFactory.listByRegistry(registry).size());
        return json;
    }

    private static JsonObject toJson(ContainerRegistryImage image) {
        JsonObject json = new JsonObject();
        json.addProperty("id", image.getId());
        json.addProperty("autoSync", image.getAutoSync());
        json.addProperty("repository", image.getRepository());
        json.addProperty("tag", image.getTag());
        JsonArray arches = new JsonArray();
        image.getArches().stream().sorted().forEach(arches::add);
        json.add("arches", arches);
        json.addProperty("trackLatest", image.isTrackLatest());
        json.addProperty("tagPattern", image.getTagPattern() != null ? image.getTagPattern() : "");
        json.addProperty("keepPreviousCount", image.getKeepPreviousCount());
        json.add("tags", toJsonTags(image));
        json.addProperty("lastSyncStatus", image.getLastSyncStatus() != null ? image.getLastSyncStatus() : "");
        json.addProperty("lastSyncDate", image.getLastSyncDate() != null ? image.getLastSyncDate().getTime() : null);
        json.addProperty("digest", image.getDigest() != null ? image.getDigest() : "");
        json.addProperty("sizeBytes", image.getSizeBytes());
        json.addProperty("errorMessage", image.getErrorMessage() != null ? image.getErrorMessage() : "");
        return json;
    }

    /**
     * Serializes the local tags a mirrored repository currently holds, besides its
     * current one, as recorded by the scan script.
     *
     * @param image the mirrored repository
     * @return the JSON array of tags
     */
    private static JsonArray toJsonTags(ContainerRegistryImage image) {
        JsonArray tags = new JsonArray();
        for (ContainerRegistryImageTag tag : ContainerRegistryImageFactory.listTags(image)) {
            JsonObject json = new JsonObject();
            json.addProperty("tag", tag.getTag());
            json.addProperty("arch", tag.getArch());
            json.addProperty("digest", tag.getDigest() != null ? tag.getDigest() : "");
            json.addProperty("sizeBytes", tag.getSizeBytes());
            tags.add(json);
        }
        return tags;
    }
}
