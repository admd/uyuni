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
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.redhat.rhn.domain.containerregistry.ContainerRegistry;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryImage;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryImageFactory;
import com.redhat.rhn.testing.ContainerRegistryTestUtils;
import com.redhat.rhn.testing.SparkTestUtils;

import com.suse.utils.Json;

import com.google.gson.JsonObject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import spark.Request;

/**
 * Tests the endpoints the web UI uses to mirror container repositories.
 */
public class ContainerRegistryControllerTest extends BaseControllerTestCase {

    private static final String ADD_URL = "/manager/api/admin/containerregistry/:id/images/add";

    private ContainerRegistry registry;

    @BeforeEach
    public void setUpRegistry() {
        registry = ContainerRegistryTestUtils.createRegistry("registry.mgr", user);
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
        // "latest" has no numeric series, so tracking cannot be honoured. The
        // row must be stored pinned; a tracked row without a pattern is
        // rejected by the suse_cntregimage_trackpattern_ck constraint.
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
        assertTrue(image.getTagPattern().contains("5\\.2"), "the pattern selects the 5.2 series");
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
    public void testAddImageStoresTheRequestedArchitectures() throws Exception {
        Map<String, Object> payload = payload("suse/kea", "5.2.1", true);
        payload.put("arches", List.of("amd64", "arm64"));

        ContainerRegistryController.addImage(addImageRequest(payload), response, user);

        ContainerRegistryImage image = ContainerRegistryImageFactory
                .lookupByRepository("suse/kea").orElseThrow();
        assertEquals(2, image.getArches().size());
        assertTrue(image.getArches().contains("amd64"));
        assertTrue(image.getArches().contains("arm64"));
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
}
