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

import com.redhat.rhn.common.conf.Config;
import com.redhat.rhn.common.conf.ConfigDefaults;
import com.redhat.rhn.common.hibernate.HibernateFactory;
import com.redhat.rhn.domain.access.AccessGroupFactory;
import com.redhat.rhn.domain.containerregistry.ContainerRegistry;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryMirror;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryMirrorFactory;
import com.redhat.rhn.domain.notification.UserNotificationFactory;
import com.redhat.rhn.domain.notification.types.ContainerRegistrySyncFailed;
import com.redhat.rhn.domain.notification.types.ContainerRegistrySyncFinished;
import com.redhat.rhn.domain.notification.types.NotificationData;
import com.redhat.rhn.domain.org.Org;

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

        Optional<List<Long>> explicitMirrorIds = getMirrorIds(jobDataMap);
        List<Long> targetMirrorIds;
        if (explicitMirrorIds.isPresent()) {
            // explicit per-mirror sync, requested by the UI/API for a specific selection
            targetMirrorIds = explicitMirrorIds.get();
        }
        else {
            // Whether an explicit whole-registry sync (XML-RPC syncNow/scheduleSync) or the
            // default nightly schedule (no parameters at all): only ever sync mirrors the
            // admin has explicitly opted in by syncing them at least once before
            // (auto_sync=true), never every configured mirror. An explicit registry_id/
            // registry_ids further narrows this to just those registries' auto_sync mirrors.
            List<ContainerRegistryMirror> autoSyncMirrors = ContainerRegistryMirrorFactory.listAutoSync();
            if (jobDataMap != null &&
                    (jobDataMap.containsKey("registry_id") || jobDataMap.containsKey("registry_ids"))) {
                Set<Long> registryIds = new HashSet<>(getRegistryIds(jobDataMap));
                autoSyncMirrors = autoSyncMirrors.stream()
                        .filter(mirror -> registryIds.contains(mirror.getRegistry().getId()))
                        .toList();
            }
            targetMirrorIds = autoSyncMirrors.stream().map(ContainerRegistryMirror::getId).toList();
        }

        syncMirrorGroups(groupMirrorsByRegistry(targetMirrorIds));
    }

    private void syncMirrorGroups(Map<ContainerRegistry, List<Long>> groups) {
        for (Map.Entry<ContainerRegistry, List<Long>> entry : groups.entrySet()) {
            syncRegistry(entry.getKey(), entry.getValue());
        }
    }

    private Map<ContainerRegistry, List<Long>> groupMirrorsByRegistry(List<Long> mirrorIds) {
        Map<ContainerRegistry, List<Long>> result = new LinkedHashMap<>();
        for (Long mirrorId : mirrorIds) {
            ContainerRegistryMirrorFactory.lookupById(mirrorId).ifPresentOrElse(
                    mirror -> result.computeIfAbsent(mirror.getRegistry(), r -> new ArrayList<>()).add(mirrorId),
                    () -> log.error("No such container registry mirror with id {}", mirrorId));
        }
        return result;
    }

    private void syncRegistry(ContainerRegistry registry, List<Long> mirrorIds) {
        log.info("Syncing container registry: {}", registry.getLabel());

        Long registryId = registry.getId();
        String[] cmd = getSyncCommand(registry, mirrorIds).toArray(new String[0]);
        String registryLabel = registry.getLabel();
        Org registryOrg = registry.getOrg();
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

        UserNotificationFactory.storeNotificationMessageFor(
            UserNotificationFactory.createNotificationMessage(notificationData),
            Set.of(AccessGroupFactory.getChannelAdmin()),
            Optional.ofNullable(registryOrg)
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
     * Gets the ids of specific container registry mirrors in a schedule/job data map, if
     * any were given ("mirror_ids").
     *
     * @param dataMap the data map
     * @return the mirror ids, if "mirror_ids" was set
     */
    @SuppressWarnings("unchecked")
    public static Optional<List<Long>> getMirrorIds(final Map<String, Object> dataMap) {
        if (dataMap == null || !dataMap.containsKey("mirror_ids")) {
            return Optional.empty();
        }

        List<Long> result = new LinkedList<>();
        for (String mirrorId : (List<String>) dataMap.get("mirror_ids")) {
            try {
                result.add(Long.parseLong(mirrorId));
            }
            catch (NumberFormatException nfe) {
                // there is a mirror id but it is not valid
            }
        }
        return Optional.of(result);
    }

    private static List<String> getSyncCommand(ContainerRegistry registry, List<Long> mirrorIds) {
        List<String> cmd = new ArrayList<>();
        cmd.add(Config.get().getString(ConfigDefaults.CONTAINER_REGISTRY_SYNC_PATH,
                "/usr/bin/uyuni-container-registry-sync"));
        cmd.add("--registry-id");
        cmd.add(registry.getId().toString());
        if (mirrorIds != null) {
            for (Long mirrorId : mirrorIds) {
                cmd.add("--mirror-id");
                cmd.add(mirrorId.toString());
            }
        }
        cmd.add("--non-interactive");
        return cmd;
    }
}
