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

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class ContainerRegistryFactoryTest extends BaseTestCaseWithUser {

    @Test
    public void testListAllReturnsCreds() {
        ContainerRegistry registry = createRegistry("myregistry", user);
        List<ContainerRegistry> list = ContainerRegistryFactory.listAll();

        assertEquals(1, list.size());
        assertEquals(registry, list.get(0));
        assertNull(list.get(0).getCreds());

        RegistryCredentials creds = createCredentials();
        ContainerRegistry registryWithCreds = createRegistry("myregistrywithcreds", creds, user);

        list = ContainerRegistryFactory.listAll();
        assertEquals(2, list.size());
        ContainerRegistry result = list.stream().filter(registryWithCreds::equals).findFirst().get();
        assertEquals(creds, result.getCreds());
    }

    @Test
    public void testListAll() {
        int before = ContainerRegistryFactory.listAll().size();

        ContainerRegistry registry = createRegistry("myregistry", user);
        ContainerRegistry otherRegistry = createRegistry("otherregistry", user);

        List<ContainerRegistry> all = ContainerRegistryFactory.listAll();
        assertEquals(before + 2, all.size());
        assertTrue(all.contains(registry));
        assertTrue(all.contains(otherRegistry));
    }

    @Test
    public void testLookupByLabel() {
        ContainerRegistry registry = createRegistry("myregistry", user);

        ContainerRegistry found = ContainerRegistryFactory.lookupByLabel("myregistry").get();
        assertEquals(registry, found);
        assertNull(found.getCreds());

        assertFalse(ContainerRegistryFactory.lookupByLabel("no-such-registry").isPresent());
    }

    @Test
    public void testLookupById() {
        ContainerRegistry registry = createRegistry("myregistry", user);
        assertNotNull(registry.getId());

        Optional<ContainerRegistry> lookup = ContainerRegistryFactory.lookupById(registry.getId());
        assertTrue(lookup.isPresent());
        assertEquals(registry, lookup.get());

        assertFalse(ContainerRegistryFactory.lookupById(registry.getId() + 1).isPresent());
    }

    @Test
    public void testLookupDefault() {
        assertFalse(ContainerRegistryFactory.lookupDefault().isPresent());

        ContainerRegistry registry = createRegistry("myregistry", user);
        assertFalse(ContainerRegistryFactory.lookupDefault().isPresent());

        registry.setDefault(true);
        ContainerRegistryFactory.save(registry);
        TestUtils.flushAndEvict(registry);

        assertEquals(registry, ContainerRegistryFactory.lookupDefault().get());
    }

    @Test
    public void testCreateCredentials() {
        Map<String, String> params = new HashMap<>();
        assertNull(ContainerRegistryFactory.createCredentials(params));

        params.put(ContainerRegistryFactory.USER_KEY, "admin");
        params.put(ContainerRegistryFactory.PASS_KEY, "secret");
        RegistryCredentials creds = ContainerRegistryFactory.createCredentials(params);
        assertNotNull(creds);
        assertEquals("admin", creds.getUsername());
        assertEquals("secret", creds.getPassword());
    }

    @Test
    public void testDelete() {
        ContainerRegistry registry = createRegistry("myregistry", user);
        createImage(registry, "suse/kea", "3.0", "amd64");

        ContainerRegistryFactory.delete(registry);

        assertFalse(ContainerRegistryFactory.lookupByLabel("myregistry").isPresent());
        assertTrue(ContainerRegistryImageFactory.listByRegistry(registry).isEmpty());
    }
}
