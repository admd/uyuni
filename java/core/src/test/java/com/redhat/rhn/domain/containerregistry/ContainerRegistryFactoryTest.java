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
import static com.redhat.rhn.testing.ContainerRegistryTestUtils.createMirror;
import static com.redhat.rhn.testing.ContainerRegistryTestUtils.createRegistry;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.redhat.rhn.domain.credentials.RegistryCredentials;
import com.redhat.rhn.domain.org.Org;
import com.redhat.rhn.domain.org.OrgFactory;
import com.redhat.rhn.domain.user.User;
import com.redhat.rhn.testing.BaseTestCaseWithUser;
import com.redhat.rhn.testing.UserTestUtils;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class ContainerRegistryFactoryTest extends BaseTestCaseWithUser {

    @Test
    public void testListByOrg() {
        assertTrue(ContainerRegistryFactory.listByOrg(user.getOrg()).isEmpty());

        ContainerRegistry registry = createRegistry("myregistry", user);
        List<ContainerRegistry> list = ContainerRegistryFactory.listByOrg(user.getOrg());

        assertEquals(1, list.size());
        assertEquals(registry, list.get(0));
        assertNull(list.get(0).getCreds());

        RegistryCredentials creds = createCredentials();
        ContainerRegistry registryWithCreds = createRegistry("myregistrywithcreds", creds, user);

        list = ContainerRegistryFactory.listByOrg(user.getOrg());
        assertEquals(2, list.size());
        ContainerRegistry result = list.stream().filter(registryWithCreds::equals).findFirst().get();
        assertEquals(creds, result.getCreds());
    }

    @Test
    public void testListAll() {
        int before = ContainerRegistryFactory.listAll().size();

        ContainerRegistry registry = createRegistry("myregistry", user);

        Org otherOrg = OrgFactory.createOrg();
        otherOrg.setName("other org");
        otherOrg = OrgFactory.save(otherOrg);
        User otherUser = UserTestUtils.createUser("otheruser", otherOrg.getId());
        ContainerRegistry otherRegistry = createRegistry("otherregistry", otherUser);

        List<ContainerRegistry> all = ContainerRegistryFactory.listAll();
        assertEquals(before + 2, all.size());
        assertTrue(all.contains(registry));
        assertTrue(all.contains(otherRegistry));
    }

    @Test
    public void testLookupByLabelAndOrg() {
        ContainerRegistry registry = createRegistry("myregistry", user);

        ContainerRegistry found = ContainerRegistryFactory.lookupByLabelAndOrg("myregistry", user.getOrg()).get();
        assertEquals(registry, found);
        assertNull(found.getCreds());

        Org org = OrgFactory.createOrg();
        org.setName("foreign org");
        org = OrgFactory.save(org);

        assertFalse(ContainerRegistryFactory.lookupByLabelAndOrg("myregistry", org).isPresent());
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
    public void testLookupByIdAndOrg() {
        ContainerRegistry registry = createRegistry("myregistry", user);
        assertNotNull(registry.getId());

        Optional<ContainerRegistry> lookup =
                ContainerRegistryFactory.lookupByIdAndOrg(registry.getId(), user.getOrg());
        assertTrue(lookup.isPresent());
        assertEquals(registry, lookup.get());

        Org org = OrgFactory.createOrg();
        org.setName("foreign org");
        org = OrgFactory.save(org);

        lookup = ContainerRegistryFactory.lookupByIdAndOrg(registry.getId(), org);
        assertFalse(lookup.isPresent());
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
        createMirror(registry, "suse/kea", "3.0", "amd64");

        ContainerRegistryFactory.delete(registry);

        assertFalse(ContainerRegistryFactory.lookupByLabelAndOrg("myregistry", user.getOrg()).isPresent());
        assertTrue(ContainerRegistryMirrorFactory.listByRegistry(registry).isEmpty());
    }
}
