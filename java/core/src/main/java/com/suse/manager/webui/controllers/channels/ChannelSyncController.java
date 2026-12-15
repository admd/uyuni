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
package com.suse.manager.webui.controllers.channels;

import static com.suse.manager.webui.utils.SparkApplicationHelper.badRequest;
import static com.suse.manager.webui.utils.SparkApplicationHelper.forbidden;
import static com.suse.manager.webui.utils.SparkApplicationHelper.notFound;
import static com.suse.manager.webui.utils.SparkApplicationHelper.result;
import static com.suse.manager.webui.utils.SparkApplicationHelper.serviceUnavailable;
import static com.suse.manager.webui.utils.SparkApplicationHelper.withUser;
import static spark.Spark.get;
import static spark.Spark.post;

import com.redhat.rhn.common.localization.LocalizationService;
import com.redhat.rhn.domain.channel.Channel;
import com.redhat.rhn.domain.channel.ChannelFactory;
import com.redhat.rhn.domain.channel.ChannelFilter;
import com.redhat.rhn.domain.channel.PackageFilter;
import com.redhat.rhn.domain.user.User;
import com.redhat.rhn.frontend.dto.SetupWizardProductDto.SyncStatus;
import com.redhat.rhn.manager.channel.ChannelManager;
import com.redhat.rhn.manager.setup.ProductSyncManager;
import com.redhat.rhn.taskomatic.TaskomaticApi;
import com.redhat.rhn.taskomatic.TaskomaticApiException;

import com.suse.manager.webui.utils.gson.ResultJson;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import org.apache.commons.lang3.StringUtils;

import java.util.Date;
import java.util.List;
import java.util.Map;

import spark.Request;
import spark.Response;

/**
 * Spark controller for the synchronization settings of a channel: auto-sync, package filters and sync status.
 */
public class ChannelSyncController {

    private static final Gson GSON = new GsonBuilder().create();

    private final TaskomaticApi taskomaticApi;

    /**
     * @param taskomaticApiIn the taskomatic API, used to schedule synchronizations
     */
    public ChannelSyncController(TaskomaticApi taskomaticApiIn) {
        this.taskomaticApi = taskomaticApiIn;
    }

    /** Invoked from Router. Init the routes of the channel synchronization page. */
    public void initRoutes() {
        get("/manager/api/channels/:id/sync", withUser(this::getSettings));
        post("/manager/api/channels/:id/sync", withUser(this::saveSettings));
    }

    /**
     * The state of the synchronization settings, as shown by the page.
     */
    static class SyncSettingsJson {
        private final boolean autoSync;
        private final String filters;
        private final boolean hasRepositories;
        private final String status;
        private final Date lastSynced;
        private final boolean canEdit;

        SyncSettingsJson(Channel channel, SyncStatus statusIn, boolean canEditIn) {
            this.autoSync = channel.isAutoSync();
            this.filters = PackageFilter.format(ChannelFactory.lookupChannelFilters(channel));
            this.hasRepositories = !channel.getSources().isEmpty();
            this.status = statusIn == null ? null : statusIn.getStage().name();
            this.lastSynced = channel.getLastSynced();
            this.canEdit = canEditIn;
        }
    }

    /**
     * The settings sent by the page.
     */
    private static class SyncSettingsRequest {
        private boolean autoSync;
        private String filters;
        private boolean syncNow;
    }

    /**
     * Get the synchronization settings of a channel
     *
     * @param req the request
     * @param res the response
     * @param user the current user
     * @return the json response
     */
    public String getSettings(Request req, Response res, User user) {
        Channel channel = lookupChannel(req, user);
        if (channel == null) {
            return notFound(res, message("channel.sync.notfound"));
        }
        return settingsResponse(res, user, channel);
    }

    /**
     * Save the synchronization settings of a channel, and optionally start a synchronization
     *
     * @param req the request
     * @param res the response
     * @param user the current user
     * @return the json response
     */
    public String saveSettings(Request req, Response res, User user) {
        Channel channel = lookupChannel(req, user);
        if (channel == null) {
            return notFound(res, message("channel.sync.notfound"));
        }
        if (!ChannelManager.canChangeChannelFilters(user, channel)) {
            return forbidden(res, message("channel.sync.forbidden"));
        }

        SyncSettingsRequest settings = GSON.fromJson(req.body(), SyncSettingsRequest.class);
        if (settings.syncNow && channel.getSources().isEmpty()) {
            return badRequest(res, message("repos.jsp.channel.norepos"));
        }

        try {
            ChannelFactory.setChannelFilters(channel,
                    PackageFilter.parse(StringUtils.defaultString(settings.filters), ChannelFilter::new));
        }
        catch (IllegalArgumentException e) {
            return badRequest(res, message(e.getMessage()));
        }
        channel.setAutoSync(settings.autoSync);
        ChannelFactory.save(channel);

        if (settings.syncNow) {
            try {
                scheduleSync(channel, user);
            }
            catch (TaskomaticApiException e) {
                return serviceUnavailable(res, message("repos.jsp.message.taskomaticdown"));
            }
        }
        return settingsResponse(res, user, channel);
    }

    private void scheduleSync(Channel channel, User user) throws TaskomaticApiException {
        // vendor channels are not owned by the organization of the user
        if (channel.isVendorChannel()) {
            taskomaticApi.scheduleSingleRepoSync(List.of(channel));
        }
        else {
            taskomaticApi.scheduleSingleRepoSync(channel, user);
        }
    }

    private static String message(String key) {
        return LocalizationService.getInstance().getMessage(key);
    }

    private static Channel lookupChannel(Request req, User user) {
        return ChannelFactory.lookupByIdAndUser(Long.parseLong(req.params("id")), user);
    }

    private static String settingsResponse(Response res, User user, Channel channel) {
        // channels without repositories, for example clones, are filled by other means and have no sync status
        SyncStatus status = channel.getSources().isEmpty() ? null :
                new ProductSyncManager().getChannelSyncStatus(channel.getLabel(), Map.of(channel.getLabel(), channel));
        boolean canEdit = ChannelManager.canChangeChannelFilters(user, channel);
        SyncSettingsJson json = new SyncSettingsJson(channel, status, canEdit);
        return result(res, ResultJson.success(json), new TypeToken<>() { });
    }
}
