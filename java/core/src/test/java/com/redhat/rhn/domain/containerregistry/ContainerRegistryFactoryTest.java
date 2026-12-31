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
package com.redhat.rhn.domain.containerregistry;

import static com.redhat.rhn.testing.ContainerRegistryTestUtils.createCredentials;
import static com.redhat.rhn.testing.ContainerRegistryTestUtils.createImage;
import static com.redhat.rhn.testing.ContainerRegistryTestUtils.createRegistry;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.redhat.rhn.domain.credentials.RegistryCredentials;
import com.redhat.rhn.testing.BaseTestCaseWithUser;
import com.redhat.rhn.testing.TestUtils;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

public class ContainerRegistryFactoryTest extends BaseTestCaseWithUser {

    @Test
    public void testListAllReturnsCreds() {
        int before = ContainerRegistryFactory.listAll().size();
        ContainerRegistry registry = createRegistry("myregistry");

        List<ContainerRegistry> list = ContainerRegistryFactory.listAll();
        assertEquals(before + 1, list.size());
        assertNull(list.stream().filter(registry::equals).findFirst().get().getCreds());

        RegistryCredentials creds = createCredentials();
        ContainerRegistry registryWithCreds = createRegistry("myregistrywithcreds", creds);

        list = ContainerRegistryFactory.listAll();
        assertEquals(before + 2, list.size());
        ContainerRegistry result = list.stream().filter(registryWithCreds::equals).findFirst().get();
        assertEquals(creds, result.getCreds());
    }

    @Test
    public void testLookupByLabel() {
        ContainerRegistry registry = createRegistry("myregistry");

        ContainerRegistry found = ContainerRegistryFactory.lookupByLabel("myregistry").get();
        assertEquals(registry, found);
        assertNull(found.getCreds());

        assertFalse(ContainerRegistryFactory.lookupByLabel("no-such-registry").isPresent());
    }

    @Test
    public void testLookupById() {
        ContainerRegistry registry = createRegistry("myregistry");
        TestUtils.flushAndEvict(registry);

        Optional<ContainerRegistry> lookup = ContainerRegistryFactory.lookupById(registry.getId());
        assertTrue(lookup.isPresent());
        assertEquals("myregistry", lookup.get().getLabel());

        assertFalse(ContainerRegistryFactory.lookupById(registry.getId() + 1).isPresent());
    }

    @Test
    public void testCreateCredentials() {
        assertNull(ContainerRegistryFactory.createCredentials(null, "secret"));
        assertNull(ContainerRegistryFactory.createCredentials("", "secret"));

        RegistryCredentials creds = ContainerRegistryFactory.createCredentials("admin", "secret");
        assertNotNull(creds);
        assertEquals("admin", creds.getUsername());
        assertEquals("secret", creds.getPassword());
    }

    @Test
    public void testDelete() {
        ContainerRegistry registry = createRegistry("myregistry");
        ContainerRegistryImage image = createImage(registry, "suse/kea", "3.0", "amd64");
        Long imageId = image.getId();

        ContainerRegistryFactory.delete(registry);
        TestUtils.flushAndEvict(registry);

        assertFalse(ContainerRegistryFactory.lookupByLabel("myregistry").isPresent());
        assertFalse(ContainerRegistryImageFactory.lookupById(imageId).isPresent());
    }
}
