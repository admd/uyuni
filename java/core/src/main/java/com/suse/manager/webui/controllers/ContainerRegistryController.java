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
import static com.suse.manager.webui.utils.SparkApplicationHelper.withUser;
import static com.suse.manager.webui.utils.SparkApplicationHelper.withUserPreferences;
import static spark.Spark.get;
import static spark.Spark.post;

import com.redhat.rhn.domain.containerregistry.ContainerRegistry;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryFactory;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryMirror;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryMirrorFactory;
import com.redhat.rhn.domain.user.User;
import com.redhat.rhn.taskomatic.TaskomaticApi;
import com.redhat.rhn.taskomatic.TaskomaticApiException;

import com.suse.manager.webui.errors.NotFoundException;
import com.suse.manager.webui.utils.gson.ContainerRegistryCreateRequest;
import com.suse.manager.webui.utils.gson.ContainerRegistryMirrorRequest;
import com.suse.manager.webui.utils.gson.ResultJson;
import com.suse.utils.Json;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;

import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpStatus;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Arrays;
import java.util.HashMap;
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
                withUserPreferences(withCsrfToken(withUser(ContainerRegistryController::listView))), jade);
        get("/manager/admin/setup/containerregistry/create",
                withCsrfToken(withUser(ContainerRegistryController::createView)), jade);
        get("/manager/admin/setup/containerregistry/edit/:id",
                withCsrfToken(withUser(ContainerRegistryController::editView)), jade);
        get("/manager/admin/setup/containerregistry/view/:id",
                withCsrfToken(withUser(ContainerRegistryController::detailView)), jade);

        get("/manager/api/admin/containerregistry", withUser(ContainerRegistryController::list));
        get("/manager/api/admin/containerregistry/:id", withUser(ContainerRegistryController::getSingle));
        post("/manager/api/admin/containerregistry/create", withUser(ContainerRegistryController::create));
        post("/manager/api/admin/containerregistry/update/:id", withUser(ContainerRegistryController::update));
        post("/manager/api/admin/containerregistry/delete", withUser(ContainerRegistryController::delete));

        get("/manager/api/admin/containerregistry/:id/mirrors",
                withUser(ContainerRegistryController::listMirrors));
        post("/manager/api/admin/containerregistry/:id/mirrors/add",
                withUser(ContainerRegistryController::addMirror));
        post("/manager/api/admin/containerregistry/:id/mirrors/remove",
                withUser(ContainerRegistryController::removeMirror));

        post("/manager/api/admin/containerregistry/:id/sync", withUser(ContainerRegistryController::syncNow));
        get("/manager/api/admin/containerregistry/:id/schedule",
                withUser(ContainerRegistryController::getSchedule));
        post("/manager/api/admin/containerregistry/:id/schedule",
                withUser(ContainerRegistryController::setSchedule));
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
     * Processes a GET request to list all container registries of the user's org
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the result JSON object
     */
    public static Object list(Request req, Response res, User user) {
        List<JsonObject> registries = ContainerRegistryFactory.listByOrg(user.getOrg()).stream()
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
        if (ContainerRegistryFactory.lookupByLabelAndOrg(createRequest.getLabel(), user.getOrg()).isPresent()) {
            return result(res, ResultJson.error("label_exists"), new TypeToken<>() { });
        }

        ContainerRegistry registry = new ContainerRegistry();
        registry.setLabel(createRequest.getLabel());
        registry.setUri(createRequest.getUri());
        registry.setOrg(user.getOrg());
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
                .map(id -> ContainerRegistryFactory.lookupByIdAndOrg(id, user.getOrg()))
                .filter(Optional::isPresent)
                .map(Optional::get)
                .collect(Collectors.toList());
        if (registries.size() < ids.size()) {
            return result(res, ResultJson.error("not_found"), new TypeToken<>() { });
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
    public static Object listMirrors(Request req, Response res, User user) {
        ContainerRegistry registry = lookupRegistry(parseId(req), user);
        List<JsonObject> mirrors = ContainerRegistryMirrorFactory.listByRegistry(registry).stream()
                .map(ContainerRegistryController::toJson)
                .collect(Collectors.toList());
        return json(res, mirrors, new TypeToken<>() { });
    }

    /**
     * Processes a POST request to add a repository/tag/architecture to mirror from a container registry
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the result JSON object
     */
    public static Object addMirror(Request req, Response res, User user) {
        ContainerRegistry registry = lookupRegistry(parseId(req), user);
        ContainerRegistryMirrorRequest mirrorRequest = parseMirrorRequest(req);

        if (StringUtils.isEmpty(mirrorRequest.getRepository()) || StringUtils.isEmpty(mirrorRequest.getTag()) ||
                StringUtils.isEmpty(mirrorRequest.getArch())) {
            return result(res, ResultJson.error("repository_tag_arch_required"), new TypeToken<>() { });
        }
        if (ContainerRegistryMirrorFactory.lookupByCoordinates(registry, mirrorRequest.getRepository(),
                mirrorRequest.getTag(), mirrorRequest.getArch()).isPresent()) {
            return result(res, ResultJson.error("mirror_exists"), new TypeToken<>() { });
        }

        ContainerRegistryMirror mirror = new ContainerRegistryMirror();
        mirror.setRegistry(registry);
        mirror.setRepository(mirrorRequest.getRepository());
        mirror.setTag(mirrorRequest.getTag());
        mirror.setArch(mirrorRequest.getArch());
        ContainerRegistryMirrorFactory.save(mirror);

        return result(res, ResultJson.success(), new TypeToken<>() { });
    }

    /**
     * Processes a POST request to stop mirroring a repository/tag/architecture
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the result JSON object
     */
    public static Object removeMirror(Request req, Response res, User user) {
        ContainerRegistry registry = lookupRegistry(parseId(req), user);
        ContainerRegistryMirrorRequest mirrorRequest = parseMirrorRequest(req);

        Optional<ContainerRegistryMirror> mirror = ContainerRegistryMirrorFactory.lookupByCoordinates(
                registry, mirrorRequest.getRepository(), mirrorRequest.getTag(), mirrorRequest.getArch());
        if (mirror.isEmpty()) {
            return result(res, ResultJson.error("not_found"), new TypeToken<>() { });
        }

        ContainerRegistryMirrorFactory.delete(mirror.get());
        return result(res, ResultJson.success(), new TypeToken<>() { });
    }

    /**
     * Processes a POST request to trigger an immediate synchronization of a container registry
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the result JSON object
     */
    public static Object syncNow(Request req, Response res, User user) {
        ContainerRegistry registry = lookupRegistry(parseId(req), user);
        try {
            new TaskomaticApi().scheduleSingleContainerRegistrySync(registry, user);
        }
        catch (TaskomaticApiException e) {
            LOG.error("Unable to schedule container registry sync", e);
            return result(res, ResultJson.error(e.getMessage()), new TypeToken<>() { });
        }
        return result(res, ResultJson.success(), new TypeToken<>() { });
    }

    /**
     * Processes a GET request to return the periodic synchronization schedule of a container registry
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the result JSON object
     */
    public static Object getSchedule(Request req, Response res, User user) {
        ContainerRegistry registry = lookupRegistry(parseId(req), user);
        try {
            String cronExpr = new TaskomaticApi().getContainerRegistrySyncSchedule(registry, user);
            JsonObject json = new JsonObject();
            json.addProperty("cronExpr", StringUtils.isEmpty(cronExpr) ? "" : cronExpr);
            return result(res, ResultJson.success(json), new TypeToken<>() { });
        }
        catch (TaskomaticApiException e) {
            LOG.error("Unable to look up container registry sync schedule", e);
            return result(res, ResultJson.error(e.getMessage()), new TypeToken<>() { });
        }
    }

    /**
     * Processes a POST request to set or clear the periodic synchronization schedule of a container registry
     *
     * @param req the request object
     * @param res the response object
     * @param user the authorized user
     * @return the result JSON object
     */
    public static Object setSchedule(Request req, Response res, User user) {
        ContainerRegistry registry = lookupRegistry(parseId(req), user);

        Map<String, String> body;
        try {
            body = GSON.fromJson(req.body(), new TypeToken<Map<String, String>>() { }.getType());
        }
        catch (JsonParseException e) {
            throw Spark.halt(HttpStatus.SC_BAD_REQUEST);
        }
        String cronExpr = body.get("cronExpr");

        try {
            TaskomaticApi taskomaticApi = new TaskomaticApi();
            if (StringUtils.isEmpty(cronExpr)) {
                taskomaticApi.unscheduleContainerRegistrySync(registry, user);
            }
            else {
                taskomaticApi.scheduleContainerRegistrySync(registry, user, cronExpr);
            }
            return result(res, ResultJson.success(), new TypeToken<>() { });
        }
        catch (TaskomaticApiException e) {
            LOG.error("Unable to schedule container registry sync", e);
            return result(res, ResultJson.error(e.getMessage()), new TypeToken<>() { });
        }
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
        return ContainerRegistryFactory.lookupByIdAndOrg(id, user.getOrg())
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

    private static ContainerRegistryMirrorRequest parseMirrorRequest(Request req) {
        try {
            return GSON.fromJson(req.body(), ContainerRegistryMirrorRequest.class);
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
        json.addProperty("hasCredentials", registry.getCreds() != null);
        json.addProperty("mirrorCount", ContainerRegistryMirrorFactory.listByRegistry(registry).size());
        return json;
    }

    private static JsonObject toJson(ContainerRegistryMirror mirror) {
        JsonObject json = new JsonObject();
        json.addProperty("repository", mirror.getRepository());
        json.addProperty("tag", mirror.getTag());
        json.addProperty("arch", mirror.getArch());
        json.addProperty("lastSyncStatus", mirror.getLastSyncStatus() != null ? mirror.getLastSyncStatus() : "");
        json.addProperty("lastSyncDate", mirror.getLastSyncDate() != null ? mirror.getLastSyncDate().getTime() : null);
        json.addProperty("digest", mirror.getDigest() != null ? mirror.getDigest() : "");
        json.addProperty("sizeBytes", mirror.getSizeBytes());
        json.addProperty("errorMessage", mirror.getErrorMessage() != null ? mirror.getErrorMessage() : "");
        return json;
    }
}
