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

import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
        Map<String, Object> jobData = context.getJobDetail().getJobDataMap();

        List<ContainerRegistryImage> images;
        Optional<List<Long>> imageIds = getImageIds(jobData);
        if (imageIds.isPresent()) {
            // explicit selection requested by the UI
            images = new ArrayList<>();
            for (Long imageId : imageIds.get()) {
                ContainerRegistryImageFactory.lookupById(imageId).ifPresentOrElse(images::add,
                        () -> log.error("No such container registry image with id {}", imageId));
            }
        }
        else {
            // only auto_sync images are synced, optionally narrowed to one registry
            images = ContainerRegistryImageFactory.listAutoSync();
            Set<Long> registryIds = getRegistryIds(jobData);
            if (jobData.containsKey("registry_id")) {
                images = images.stream()
                        .filter(image -> registryIds.contains(image.getRegistry().getId()))
                        .toList();
            }
        }

        Map<ContainerRegistry, List<Long>> imageIdsByRegistry = new LinkedHashMap<>();
        for (ContainerRegistryImage image : images) {
            imageIdsByRegistry.computeIfAbsent(image.getRegistry(), r -> new ArrayList<>()).add(image.getId());
        }
        imageIdsByRegistry.forEach(this::syncRegistry);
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
            notificationData = new ContainerRegistrySyncFinished(registryLabel);
        }
        catch (JobExecutionException | RhnRuntimeException e) {
            // RhnRuntimeException: the sync script could not be started at all
            notificationData = new ContainerRegistrySyncFailed(registryLabel, e.getMessage());
            log.error("Unable to sync container registry {}", registryId, e);
        }

        // registries are global, so the notification is not scoped to an organization
        UserNotificationFactory.storeNotificationMessageFor(
            UserNotificationFactory.createNotificationMessage(notificationData),
            Set.of(AccessGroupFactory.getChannelAdmin()),
            Optional.empty()
        );
    }

    private static Set<Long> getRegistryIds(Map<String, Object> dataMap) {
        Set<Long> result = new HashSet<>();
        String registryId = (String) dataMap.get("registry_id");
        if (registryId != null) {
            try {
                result.add(Long.parseLong(registryId));
            }
            catch (NumberFormatException nfe) {
                // not a valid registry id
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static Optional<List<Long>> getImageIds(Map<String, Object> dataMap) {
        if (!dataMap.containsKey("image_ids")) {
            return Optional.empty();
        }

        List<Long> result = new ArrayList<>();
        for (String imageId : (List<String>) dataMap.get("image_ids")) {
            try {
                result.add(Long.parseLong(imageId));
            }
            catch (NumberFormatException nfe) {
                // not a valid image id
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
        for (Long imageId : imageIds) {
            cmd.add("--image-id");
            cmd.add(imageId.toString());
        }
        cmd.add("--non-interactive");
        return cmd;
    }
}
