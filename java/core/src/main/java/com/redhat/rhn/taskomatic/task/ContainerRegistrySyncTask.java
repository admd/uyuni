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
import com.redhat.rhn.domain.containerregistry.ContainerRegistryFactory;
import com.redhat.rhn.domain.notification.UserNotificationFactory;
import com.redhat.rhn.domain.notification.types.ContainerRegistrySyncFailed;
import com.redhat.rhn.domain.notification.types.ContainerRegistrySyncFinished;
import com.redhat.rhn.domain.notification.types.NotificationData;
import com.redhat.rhn.domain.org.Org;

import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;

import java.util.ArrayList;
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

        for (ContainerRegistry registry : getRegistries(jobDataMap)) {
            log.info("Syncing container registry: {}", registry.getLabel());

            Long registryId = registry.getId();
            String[] cmd = getSyncCommand(registry).toArray(new String[0]);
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
    }

    /**
     * Gets the container registries to sync for a schedule/job data map: the registries
     * referenced by "registry_id"/"registry_ids", or, if neither is set (the default
     * global schedule has no per-registry parameters), every registry on the server.
     *
     * @param dataMap the data map
     * @return the registries to sync
     */
    private List<ContainerRegistry> getRegistries(final Map<String, Object> dataMap) {
        if (dataMap == null || (!dataMap.containsKey("registry_id") && !dataMap.containsKey("registry_ids"))) {
            return ContainerRegistryFactory.listAll();
        }

        List<ContainerRegistry> result = new ArrayList<>();
        for (Long registryId : getRegistryIds(dataMap)) {
            ContainerRegistryFactory.lookupById(registryId).ifPresentOrElse(result::add,
                    () -> log.error("No such container registry with registry_id {}", registryId));
        }
        return result;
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

    private static List<String> getSyncCommand(ContainerRegistry registry) {
        List<String> cmd = new ArrayList<>();
        cmd.add(Config.get().getString(ConfigDefaults.CONTAINER_REGISTRY_SYNC_PATH,
                "/usr/bin/uyuni-container-registry-sync"));
        cmd.add("--registry-id");
        cmd.add(registry.getId().toString());
        cmd.add("--non-interactive");
        return cmd;
    }
}
