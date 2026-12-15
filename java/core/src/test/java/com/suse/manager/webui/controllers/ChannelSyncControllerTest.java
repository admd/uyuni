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
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.redhat.rhn.domain.channel.Channel;
import com.redhat.rhn.domain.channel.ChannelFactory;
import com.redhat.rhn.domain.channel.ChannelFactoryTest;
import com.redhat.rhn.domain.role.RoleFactory;
import com.redhat.rhn.taskomatic.TaskomaticApi;
import com.redhat.rhn.testing.SparkTestUtils;

import com.suse.manager.webui.controllers.channels.ChannelSyncController;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.jmock.Expectations;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import spark.Request;

/**
 * Test ChannelSyncController class
 */
public class ChannelSyncControllerTest extends BaseControllerTestCase {

    private static final String URL = "http://localhost:8080/rhn/manager/api/channels/:id/sync";

    private TaskomaticApi taskomaticApi;
    private ChannelSyncController controller;

    @BeforeEach
    public void setUp() {
        taskomaticApi = context().mock(TaskomaticApi.class);
        controller = new ChannelSyncController(taskomaticApi);
    }

    @Test
    public void testGetSettings() {
        Channel channel = ChannelFactoryTest.createTestChannel(user);

        JsonObject data = data(controller.getSettings(get(channel), response, user));

        assertTrue(data.get("autoSync").getAsBoolean());
        assertEquals("", data.get("filters").getAsString());
        assertTrue(data.get("canEdit").getAsBoolean());
        assertFalse(data.get("hasRepositories").getAsBoolean());
        assertFalse(data.has("status"));
    }

    @Test
    public void testSaveSettingsAndReload() throws Exception {
        Channel channel = ChannelFactoryTest.createTestChannel(user);

        String saved = controller.saveSettings(post(channel, false, "+zsh*,kernel* -zsh-html", false), response, user);
        assertEquals(200, response.status());
        assertEquals("+zsh*,kernel* -zsh-html", data(saved).get("filters").getAsString());

        JsonObject reloaded = data(controller.getSettings(get(channel), response, user));
        assertEquals("+zsh*,kernel* -zsh-html", reloaded.get("filters").getAsString());
        assertFalse(reloaded.get("autoSync").getAsBoolean());
        assertFalse(ChannelFactory.lookupById(channel.getId()).isAutoSync());
    }

    @Test
    public void testSaveSettingsWithEmptyFiltersClearsThem() throws Exception {
        Channel channel = ChannelFactoryTest.createTestChannel(user);
        controller.saveSettings(post(channel, true, "+zsh*", false), response, user);

        controller.saveSettings(post(channel, true, "", false), response, user);

        assertEquals(List.of(), ChannelFactory.lookupChannelFilters(channel));
    }

    @Test
    public void testSaveSettingsRejectsInvalidFilters() throws Exception {
        Channel channel = ChannelFactoryTest.createTestChannel(user);

        controller.saveSettings(post(channel, false, "zsh*", false), response, user);

        assertEquals(400, response.status());
        assertEquals(List.of(), ChannelFactory.lookupChannelFilters(channel));
        assertTrue(ChannelFactory.lookupById(channel.getId()).isAutoSync());
    }

    @Test
    public void testVendorChannelsRequireSatAdmin() throws Exception {
        Channel vendorChannel = ChannelFactoryTest.createTestChannel(null, user.getOrg().getPrivateChannelFamily());

        assertFalse(data(controller.getSettings(get(vendorChannel), response, user)).get("canEdit").getAsBoolean());
        controller.saveSettings(post(vendorChannel, false, "+zsh*", false), response, user);
        assertEquals(403, response.status());
        assertEquals(List.of(), ChannelFactory.lookupChannelFilters(vendorChannel));

        user.addPermanentRole(RoleFactory.SAT_ADMIN);
        controller.saveSettings(post(vendorChannel, false, "+zsh*", false), response, user);
        assertEquals(1, ChannelFactory.lookupChannelFilters(vendorChannel).size());
    }

    @Test
    public void testSaveAndSyncNowSchedulesOneRun() throws Exception {
        Channel channel = ChannelFactoryTest.createTestChannel(user, List.of("http://localhost/repo"));

        context().checking(new Expectations() {{
            oneOf(taskomaticApi).scheduleSingleRepoSync(channel, user);
        }});

        controller.saveSettings(post(channel, true, "+zsh*", true), response, user);

        assertEquals(200, response.status());
        assertEquals(1, ChannelFactory.lookupChannelFilters(channel).size());
    }

    @Test
    public void testSyncNowWithoutRepositoriesIsRejected() throws Exception {
        Channel channel = ChannelFactoryTest.createTestChannel(user);

        // no call to taskomatic is expected
        controller.saveSettings(post(channel, true, "+zsh*", true), response, user);

        assertEquals(400, response.status());
        assertEquals(List.of(), ChannelFactory.lookupChannelFilters(channel));
    }

    private static Request get(Channel channel) {
        return SparkTestUtils.createMockRequest(URL, channel.getId());
    }

    private static Request post(Channel channel, boolean autoSync, String filters, boolean syncNow) throws Exception {
        String body = "{\"autoSync\":%s,\"filters\":\"%s\",\"syncNow\":%s}".formatted(autoSync, filters, syncNow);
        return SparkTestUtils.createMockRequestWithBody(URL, Map.of(), body, channel.getId());
    }

    private static JsonObject data(String json) {
        return JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("data");
    }
}
