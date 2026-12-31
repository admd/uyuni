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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.redhat.rhn.domain.containerregistry.ContainerRegistry;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryFactory;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryImage;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryImageFactory;
import com.redhat.rhn.testing.ContainerRegistryTestUtils;
import com.redhat.rhn.testing.SparkTestUtils;
import com.redhat.rhn.testing.TestUtils;

import com.suse.utils.Json;

import com.google.gson.JsonObject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import spark.HaltException;
import spark.Request;

/**
 * Tests the endpoints the web UI uses to mirror container repositories.
 */
public class ContainerRegistryControllerTest extends BaseControllerTestCase {

    private static final String ADD_URL = "/manager/api/admin/containerregistry/:id/images/add";
    private static final String REMOVE_URL = "/manager/api/admin/containerregistry/:id/images/remove";
    private static final String AUTO_SYNC_URL = "/manager/api/admin/containerregistry/:id/images/auto-sync/:imageId";

    private ContainerRegistry registry;

    @BeforeEach
    public void setUpRegistry() {
        registry = ContainerRegistryTestUtils.createRegistry("registry.mgr");
    }

    private Request addImageRequest(Map<String, Object> payload) throws Exception {
        return SparkTestUtils.createMockRequestWithBodyAndParams(ADD_URL, Map.of(),
                Json.GSON.toJson(payload), registry.getId());
    }

    private static Map<String, Object> payload(String repository, String tag, boolean trackLatest) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("repository", repository);
        payload.put("tag", tag);
        payload.put("arches", List.of("amd64"));
        payload.put("trackLatest", trackLatest);
        return payload;
    }

    @Test
    public void testAddLatestImagePinsItInsteadOfFailing() throws Exception {
        // a tracked row without a pattern violates suse_cntregimage_trackpattern_ck
        String result = (String) ContainerRegistryController.addImage(
                addImageRequest(payload("suse/kea", "latest", true)), response, user);

        JsonObject json = Json.GSON.fromJson(result, JsonObject.class);
        assertTrue(json.get("success").getAsBoolean(), "adding latest with tracking asked must succeed");

        ContainerRegistryImage image = ContainerRegistryImageFactory
                .lookupByRepository("suse/kea").orElseThrow();
        assertFalse(image.isTrackLatest(), "a tag without a series cannot be tracked");
        assertNull(image.getTagPattern());
        assertNull(image.getKeepPreviousCount(), "a pinned image keeps no previous tags");
    }

    @Test
    public void testAddVersionedImageTracksItsSeries() throws Exception {
        String result = (String) ContainerRegistryController.addImage(
                addImageRequest(payload("suse/kea", "5.2.1", true)), response, user);

        JsonObject json = Json.GSON.fromJson(result, JsonObject.class);
        assertTrue(json.get("success").getAsBoolean());

        ContainerRegistryImage image = ContainerRegistryImageFactory
                .lookupByRepository("suse/kea").orElseThrow();
        assertTrue(image.isTrackLatest());
        assertEquals("^5\\.2\\.\\d+(-\\d+)?$", image.getTagPattern());
    }

    @Test
    public void testAddImageWithoutTrackingStaysPinned() throws Exception {
        ContainerRegistryController.addImage(
                addImageRequest(payload("suse/kea", "5.2.1", false)), response, user);

        ContainerRegistryImage image = ContainerRegistryImageFactory
                .lookupByRepository("suse/kea").orElseThrow();
        assertFalse(image.isTrackLatest());
        assertNull(image.getTagPattern());
    }

    @Test
    public void testAddImageRequiresArches() throws Exception {
        Map<String, Object> payload = payload("suse/kea", "5.2.1", true);
        payload.remove("arches");

        String result = (String) ContainerRegistryController.addImage(
                addImageRequest(payload), response, user);

        JsonObject json = Json.GSON.fromJson(result, JsonObject.class);
        assertFalse(json.get("success").getAsBoolean());
        assertTrue(json.get("messages").toString().contains("repository_tag_arch_required"));
        assertTrue(ContainerRegistryImageFactory.lookupByRepository("suse/kea").isEmpty());
    }

    @Test
    public void testAddImageRejectsADuplicateRepository() throws Exception {
        ContainerRegistryTestUtils.createImage(registry, "suse/kea", "5.2.1", "amd64");

        String result = (String) ContainerRegistryController.addImage(
                addImageRequest(payload("suse/kea", "5.2.2", true)), response, user);

        JsonObject json = Json.GSON.fromJson(result, JsonObject.class);
        assertFalse(json.get("success").getAsBoolean());
        assertTrue(json.get("messages").toString().contains("image_exists"));
    }

    @Test
    public void testAddImageRejectsADuplicateRepositoryOfAnotherRegistry() throws Exception {
        ContainerRegistryTestUtils.createImage(registry, "suse/kea", "5.2.1", "amd64");
        ContainerRegistry other = ContainerRegistryTestUtils.createRegistry("registry.other");

        Request request = SparkTestUtils.createMockRequestWithBodyAndParams(ADD_URL, Map.of(),
                Json.GSON.toJson(payload("suse/kea", "5.2.2", true)), other.getId());
        JsonObject json = call(ContainerRegistryController.addImage(request, response, user));

        assertFalse(json.get("success").getAsBoolean());
        assertTrue(json.get("messages").toString().contains("image_exists"));
        assertTrue(json.get("messages").toString().contains("registry.mgr"));
        assertTrue(ContainerRegistryImageFactory.listByRegistry(other).isEmpty());
    }

    @Test
    public void testDeleteRemovesRegistryAndItsImages() throws Exception {
        ContainerRegistryImage image = ContainerRegistryTestUtils.createImage(registry, "suse/kea", "5.2.1", "amd64");
        Long imageId = image.getId();

        JsonObject json = call(ContainerRegistryController.delete(deleteRequest(registry.getId()), response, user));

        assertTrue(json.get("success").getAsBoolean());
        assertTrue(ContainerRegistryFactory.lookupByLabel("registry.mgr").isEmpty());
        assertTrue(ContainerRegistryImageFactory.lookupById(imageId).isEmpty());
    }

    @Test
    public void testDeleteDefaultRegistryIsRejected() throws Exception {
        registry.setDefault(true);
        ContainerRegistryFactory.save(registry);

        JsonObject json = call(ContainerRegistryController.delete(deleteRequest(registry.getId()), response, user));

        assertFalse(json.get("success").getAsBoolean());
        assertTrue(json.get("messages").toString().contains("registry_is_default"));
        assertTrue(ContainerRegistryFactory.lookupByLabel("registry.mgr").isPresent());
    }

    @Test
    public void testDeleteUnknownRegistryIsRejected() throws Exception {
        JsonObject json = call(ContainerRegistryController.delete(
                deleteRequest(registry.getId() + 1000), response, user));

        assertFalse(json.get("success").getAsBoolean());
        assertTrue(json.get("messages").toString().contains("not_found"));
        assertTrue(ContainerRegistryFactory.lookupByLabel("registry.mgr").isPresent());
    }

    @Test
    public void testSetImageAutoSync() throws Exception {
        ContainerRegistryImage image = ContainerRegistryTestUtils.createImage(registry, "suse/kea", "5.2.1", "amd64");

        Request request = SparkTestUtils.createMockRequestWithBody(AUTO_SYNC_URL, Map.of(), "{\"autoSync\":true}",
                registry.getId(), image.getId());
        JsonObject json = call(ContainerRegistryController.setImageAutoSync(request, response, user));

        assertTrue(json.get("success").getAsBoolean());
        TestUtils.flushAndEvict(image);
        assertTrue(ContainerRegistryImageFactory.lookupById(image.getId()).orElseThrow().getAutoSync());
    }

    @Test
    public void testSetImageAutoSyncWithoutValueIsRejected() throws Exception {
        ContainerRegistryImage image = ContainerRegistryTestUtils.createImage(registry, "suse/kea", "5.2.1", "amd64");

        Request request = SparkTestUtils.createMockRequestWithBody(AUTO_SYNC_URL, Map.of(), "{}",
                registry.getId(), image.getId());

        assertThrows(HaltException.class,
                () -> ContainerRegistryController.setImageAutoSync(request, response, user));
    }

    @Test
    public void testSetImageAutoSyncOfAnotherRegistryIsRejected() throws Exception {
        ContainerRegistry other = ContainerRegistryTestUtils.createRegistry("registry.other");
        ContainerRegistryImage image = ContainerRegistryTestUtils.createImage(other, "suse/kea", "5.2.1", "amd64");

        Request request = SparkTestUtils.createMockRequestWithBody(AUTO_SYNC_URL, Map.of(), "{\"autoSync\":true}",
                registry.getId(), image.getId());
        JsonObject json = call(ContainerRegistryController.setImageAutoSync(request, response, user));

        assertFalse(json.get("success").getAsBoolean());
        assertTrue(json.get("messages").toString().contains("not_found"));
        assertFalse(image.getAutoSync());
    }

    @Test
    public void testSyncImagesOfAnotherRegistryIsRejected() throws Exception {
        ContainerRegistry other = ContainerRegistryTestUtils.createRegistry("registry.other");
        ContainerRegistryImage image = ContainerRegistryTestUtils.createImage(other, "suse/kea", "5.2.1", "amd64");

        Request request = SparkTestUtils.createMockRequestWithBody(
                "/manager/api/admin/containerregistry/:id/images/sync", Map.of(),
                "[" + image.getId() + "]", registry.getId());
        JsonObject json = call(ContainerRegistryController.syncImages(request, response, user));

        assertFalse(json.get("success").getAsBoolean());
        assertTrue(json.get("messages").toString().contains("not_found"));
        assertFalse(image.getAutoSync());
    }

    @Test
    public void testRemoveImageOfAnotherRegistryIsRejected() throws Exception {
        ContainerRegistry other = ContainerRegistryTestUtils.createRegistry("registry.other");
        ContainerRegistryTestUtils.createImage(other, "suse/kea", "5.2.1", "amd64");

        Map<String, Object> payload = new HashMap<>();
        payload.put("repository", "suse/kea");
        Request request = SparkTestUtils.createMockRequestWithBody(REMOVE_URL, Map.of(),
                Json.GSON.toJson(payload), registry.getId());
        JsonObject json = call(ContainerRegistryController.removeImage(request, response, user));

        assertFalse(json.get("success").getAsBoolean());
        assertTrue(json.get("messages").toString().contains("not_found"));
        assertTrue(ContainerRegistryImageFactory.lookupByRepository("suse/kea").isPresent());
    }

    @Test
    public void testUpdateKeepsTheExistingCredentialsRow() throws Exception {
        registry.setCreds(ContainerRegistryTestUtils.createCredentials());
        ContainerRegistryFactory.save(registry);
        Long credsId = registry.getCreds().getId();

        Map<String, Object> payload = new HashMap<>();
        payload.put("uri", "new.registry.uri");
        payload.put("useCredentials", true);
        payload.put("username", "newuser");
        payload.put("password", "newpass");
        Request request = SparkTestUtils.createMockRequestWithBody(
                "/manager/api/admin/containerregistry/update/:id", Map.of(),
                Json.GSON.toJson(payload), registry.getId());
        JsonObject json = call(ContainerRegistryController.update(request, response, user));

        assertTrue(json.get("success").getAsBoolean());
        TestUtils.flushAndEvict(registry);
        ContainerRegistry updated = ContainerRegistryFactory.lookupById(registry.getId()).orElseThrow();
        assertEquals("new.registry.uri", updated.getUri());
        assertEquals(credsId, updated.getCreds().getId());
        assertEquals("newuser", updated.getCreds().getUsername());
    }

    private static JsonObject call(Object result) {
        return Json.GSON.fromJson((String) result, JsonObject.class);
    }

    private static Request deleteRequest(Long... ids) throws Exception {
        return SparkTestUtils.createMockRequestWithBody("/manager/api/admin/containerregistry/delete",
                Map.of(), Json.GSON.toJson(ids));
    }
}
