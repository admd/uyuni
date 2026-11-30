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

package com.redhat.rhn.testing;

import com.redhat.rhn.domain.containerregistry.ContainerRegistry;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryMirror;
import com.redhat.rhn.domain.credentials.CredentialsFactory;
import com.redhat.rhn.domain.credentials.RegistryCredentials;
import com.redhat.rhn.domain.user.User;

/**
 * Utility methods for testing the container registry mirroring feature.
 */
public class ContainerRegistryTestUtils {

    private ContainerRegistryTestUtils() { }

    /**
     * Create registry credentials.
     * @return the credentials
     */
    public static RegistryCredentials createCredentials() {
        RegistryCredentials creds =
                CredentialsFactory.createRegistryCredentials(TestStatics.TEST_USER, "testpass");
        CredentialsFactory.storeCredentials(creds);
        return creds;
    }

    /**
     * Create a container registry.
     * @param label the label
     * @param user the user
     * @return the container registry
     */
    public static ContainerRegistry createRegistry(String label, User user) {
        return createRegistry(label, null, user);
    }

    /**
     * Create a container registry.
     * @param label the label
     * @param creds the credentials, or null
     * @param user the user
     * @return the container registry
     */
    public static ContainerRegistry createRegistry(String label, RegistryCredentials creds, User user) {
        ContainerRegistry registry = new ContainerRegistry();
        registry.setLabel(label);
        registry.setUri("my.registry.uri");
        registry.setOrg(user.getOrg());
        if (creds != null) {
            registry.setCreds(creds);
        }
        return TestUtils.saveAndFlush(registry);
    }

    /**
     * Create a mirrored repository entry under a registry.
     * @param registry the registry
     * @param repository the repository path
     * @param tag the tag
     * @param arch the OCI platform architecture
     * @return the mirror entry
     */
    public static ContainerRegistryMirror createMirror(ContainerRegistry registry, String repository, String tag,
            String arch) {
        ContainerRegistryMirror mirror = new ContainerRegistryMirror();
        mirror.setRegistry(registry);
        mirror.setRepository(repository);
        mirror.setTag(tag);
        mirror.setArch(arch);
        return TestUtils.saveAndFlush(mirror);
    }
}
