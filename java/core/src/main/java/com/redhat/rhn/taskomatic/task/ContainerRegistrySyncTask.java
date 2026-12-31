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
package com.redhat.rhn.taskomatic.task;

import com.redhat.rhn.common.RhnRuntimeException;
import com.redhat.rhn.common.conf.Config;
import com.redhat.rhn.common.conf.ConfigDefaults;
import com.redhat.rhn.common.hibernate.HibernateFactory;
import com.redhat.rhn.domain.access.AccessGroupFactory;
import com.redhat.rhn.domain.containerregistry.ContainerRegistry;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryImage;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryImageFactory;
import com.redhat.rhn.domain.notification.UserNotificationFactory;
import com.redhat.rhn.domain.notification.types.ContainerRegistrySyncFailed;
import com.redhat.rhn.domain.notification.types.ContainerRegistrySyncFinished;
import com.redhat.rhn.domain.notification.types.NotificationData;

import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Used for mirroring selected images of a container registry into the Uyuni-hosted
 * registry. This really just calls an external script.
 */
public class ContainerRegistrySyncTask extends RhnJavaJob {

    @Override
    public int getDefaultRescheduleTime() {
        return 30;
    }

    @Override
    public String getConfigNamespace() {
        return "containerregistrysync";
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void execute(JobExecutionContext context) throws JobExecutionException {
        final JobDataMap jobDataMap = context.getJobDetail().getJobDataMap();

        Optional<List<Long>> explicitImageIds = getImageIds(jobDataMap);
        List<Long> targetImageIds;
        if (explicitImageIds.isPresent()) {
            // explicit per-image sync, requested by the UI/API for a specific selection
            targetImageIds = explicitImageIds.get();
        }
        else {
            // Whether an explicit whole-registry sync (XML-RPC syncNow/scheduleSync) or the
            // default nightly schedule (no parameters at all): only ever sync images the
            // admin has explicitly opted in by syncing them at least once before
            // (auto_sync=true), never every configured image. An explicit registry_id/
            // registry_ids further narrows this to just those registries' auto_sync images.
            List<ContainerRegistryImage> autoSyncImages = ContainerRegistryImageFactory.listAutoSync();
            if (jobDataMap != null &&
                    (jobDataMap.containsKey("registry_id") || jobDataMap.containsKey("registry_ids"))) {
                Set<Long> registryIds = new HashSet<>(getRegistryIds(jobDataMap));
                autoSyncImages = autoSyncImages.stream()
                        .filter(image -> registryIds.contains(image.getRegistry().getId()))
                        .toList();
            }
            targetImageIds = autoSyncImages.stream().map(ContainerRegistryImage::getId).toList();
        }

        syncImageGroups(groupImagesByRegistry(targetImageIds));
    }

    private void syncImageGroups(Map<ContainerRegistry, List<Long>> groups) {
        for (Map.Entry<ContainerRegistry, List<Long>> entry : groups.entrySet()) {
            syncRegistry(entry.getKey(), entry.getValue());
        }
    }

    private Map<ContainerRegistry, List<Long>> groupImagesByRegistry(List<Long> imageIds) {
        Map<ContainerRegistry, List<Long>> result = new LinkedHashMap<>();
        for (Long imageId : imageIds) {
            ContainerRegistryImageFactory.lookupById(imageId).ifPresentOrElse(
                    image -> result.computeIfAbsent(image.getRegistry(), r -> new ArrayList<>()).add(imageId),
                    () -> log.error("No such container registry image with id {}", imageId));
        }
        return result;
    }

    private void syncRegistry(ContainerRegistry registry, List<Long> imageIds) {
        log.info("Syncing container registry: {}", registry.getLabel());

        Long registryId = registry.getId();
        String[] cmd = getSyncCommand(registry, imageIds).toArray(new String[0]);
        String registryLabel = registry.getLabel();
        // do not keep the transaction open while the external sync runs
        HibernateFactory.commitTransaction();
        HibernateFactory.closeSession();

        NotificationData notificationData;

        try {
            executeExtCmd(cmd);
            notificationData = new ContainerRegistrySyncFinished(registryId, registryLabel);
        }
        catch (JobExecutionException e) {
            notificationData = new ContainerRegistrySyncFailed(registryId, registryLabel, e.getMessage());
            log.error("Unable to sync container registry {}", registryId, e);
        }
        catch (RhnRuntimeException e) {
            // The command could not be started at all, most likely because the
            // sync script is missing or not executable. This surfaces as a
            // RhnRuntimeException, not a JobExecutionException, so without this
            // the failure would reach the scheduler before any notification was
            // stored: the task would show as failed while the administrator saw
            // nothing, and the run would look like it had succeeded silently.
            notificationData = new ContainerRegistrySyncFailed(registryId, registryLabel, e.getMessage());
            log.error("Unable to start the sync command for container registry {}", registryId, e);
        }

        // Registries are global, so there is no organization to scope the
        // notification to.
        UserNotificationFactory.storeNotificationMessageFor(
            UserNotificationFactory.createNotificationMessage(notificationData),
            Set.of(AccessGroupFactory.getChannelAdmin()),
            Optional.empty()
        );
    }

    /**
     * Gets the ids of container registries in a schedule/job data map.
     *
     * @param dataMap the data map
     * @return the registry ids
     */
    @SuppressWarnings("unchecked")
    public static List<Long> getRegistryIds(final Map<String, Object> dataMap) {
        List<Long> result = new LinkedList<>();
        if (dataMap != null) {
            // bulk sync case
            List<String> registryIds = (List<String>) dataMap.get("registry_ids");

            // single sync case
            if (registryIds == null) {
                registryIds = new LinkedList<>();
                String registryId = (String) dataMap.get("registry_id");
                if (registryId != null) {
                    registryIds.add(registryId);
                }
            }

            // String -> Long
            for (String registryId : registryIds) {
                try {
                    result.add(Long.parseLong(registryId));
                }
                catch (NumberFormatException nfe) {
                    // there is a registry id but it is not valid
                }
            }
        }
        return result;
    }

    /**
     * Gets the ids of specific container registry images in a schedule/job data map, if
     * any were given ("image_ids").
     *
     * @param dataMap the data map
     * @return the image ids, if "image_ids" was set
     */
    @SuppressWarnings("unchecked")
    public static Optional<List<Long>> getImageIds(final Map<String, Object> dataMap) {
        if (dataMap == null || !dataMap.containsKey("image_ids")) {
            return Optional.empty();
        }

        List<Long> result = new LinkedList<>();
        for (String imageId : (List<String>) dataMap.get("image_ids")) {
            try {
                result.add(Long.parseLong(imageId));
            }
            catch (NumberFormatException nfe) {
                // there is an image id but it is not valid
            }
        }
        return Optional.of(result);
    }

    private static List<String> getSyncCommand(ContainerRegistry registry, List<Long> imageIds) {
        List<String> cmd = new ArrayList<>();
        cmd.add(Config.get().getString(ConfigDefaults.CONTAINER_REGISTRY_SYNC_PATH,
                "/usr/bin/uyuni-container-registry-sync"));
        cmd.add("--registry-id");
        cmd.add(registry.getId().toString());
        if (imageIds != null) {
            for (Long imageId : imageIds) {
                cmd.add("--image-id");
                cmd.add(imageId.toString());
            }
        }
        cmd.add("--non-interactive");
        return cmd;
    }
}
