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
package com.redhat.rhn.frontend.xmlrpc.containerregistry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.redhat.rhn.common.hibernate.HibernateFactory;
import com.redhat.rhn.domain.containerregistry.ContainerRegistry;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryImage;
import com.redhat.rhn.frontend.xmlrpc.BaseHandlerTestCase;
import com.redhat.rhn.frontend.xmlrpc.InvalidParameterException;
import com.redhat.rhn.frontend.xmlrpc.NoSuchContainerRegistryException;
import com.redhat.rhn.frontend.xmlrpc.NoSuchContainerRegistryImageException;
import com.redhat.rhn.taskomatic.TaskomaticApi;
import com.redhat.rhn.testing.TestUtils;

import org.jmock.Expectations;
import org.jmock.Mockery;
import org.jmock.imposters.ByteBuddyClassImposteriser;
import org.jmock.junit5.JUnit5Mockery;
import org.jmock.lib.concurrent.Synchroniser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@ExtendWith(JUnit5Mockery.class)
public class ContainerRegistryHandlerTest extends BaseHandlerTestCase {

    @RegisterExtension
    protected final Mockery mockContext = new JUnit5Mockery() {{
        setThreadingPolicy(new Synchroniser());
        setImposteriser(ByteBuddyClassImposteriser.INSTANCE);
    }};

    private final ContainerRegistryHandler handler = new ContainerRegistryHandler();

    @Test
    public void testCreateAndGetRegistry() {
        int ret = handler.create(admin, "registry.mgr", "registry.suse.com", null);
        assertEquals(1, ret);

        ContainerRegistry registry = handler.getDetails(admin, "registry.mgr");
        assertEquals("registry.mgr", registry.getLabel());
        assertEquals("registry.suse.com", registry.getUri());
        assertNull(registry.getCreds(), "no credentials expected");

        try {
            handler.create(admin, "registry.mgr", "registry.suse.com", null);
            fail("Should throw InvalidParameterException.");
        }
        catch (InvalidParameterException e) {
            assertEquals("Container registry already exists.", e.getMessage());
        }
    }

    @Test
    public void testGetDetailsNoSuchRegistry() {
        try {
            handler.getDetails(admin, "does-not-exist");
            fail("Should throw NoSuchContainerRegistryException.");
        }
        catch (NoSuchContainerRegistryException e) {
            TestUtils.assertContains(e.getMessage(), "does-not-exist");
        }
    }

    @Test
    public void testDeleteRegistry() {
        int ret = handler.create(admin, "registry.mgr", "registry.suse.com", null);
        assertEquals(1, ret);

        ret = handler.delete(admin, "registry.mgr");
        assertEquals(1, ret);

        try {
            handler.getDetails(admin, "registry.mgr");
            fail("Should throw NoSuchContainerRegistryException.");
        }
        catch (NoSuchContainerRegistryException e) {
            TestUtils.assertContains(e.getMessage(), "registry.mgr");
        }
    }

    @Test
    public void testSetDetails() {
        Map<String, String> creds = new HashMap<>();
        creds.put("username", "admin");
        creds.put("password", "secret");
        int ret = handler.create(admin, "registry.mgr", "registry.suse.com", creds);
        assertEquals(1, ret);

        ContainerRegistry registry = handler.getDetails(admin, "registry.mgr");
        assertNotNull(registry.getCreds(), "credentials expected");

        Map<String, String> details = new HashMap<>();
        details.put("uri", "registry.opensuse.org");
        details.put("username", "");
        ret = handler.setDetails(admin, "registry.mgr", details);
        assertEquals(1, ret);

        registry = handler.getDetails(admin, "registry.mgr");
        assertEquals("registry.opensuse.org", registry.getUri());
        assertNull(registry.getCreds(), "credentials should have been unset");
    }

    @Test
    public void testAddListRemoveImage() {
        int ret = handler.create(admin, "registry.mgr", "registry.suse.com", null);
        assertEquals(1, ret);

        ret = handler.addImage(admin, "registry.mgr", "suse/kea", "3.0", List.of("amd64"));
        assertEquals(1, ret);

        try {
            handler.addImage(admin, "registry.mgr", "suse/kea", "3.1", List.of("amd64"));
            fail("Should throw InvalidParameterException.");
        }
        catch (InvalidParameterException e) {
            assertEquals(
                    "This repository is already mirrored from registry " +
                    "'registry.mgr'.", e.getMessage());
        }

        List<ContainerRegistryImage> images = handler.listImages(admin, "registry.mgr");
        assertEquals(1, images.size());
        assertEquals("suse/kea", images.get(0).getRepository());
        assertEquals("3.0", images.get(0).getTag());
        assertEquals(Set.of("amd64"), images.get(0).getArches());

        ret = handler.removeImage(admin, "registry.mgr", "suse/kea");
        assertEquals(1, ret);
        assertTrue(handler.listImages(admin, "registry.mgr").isEmpty());

        try {
            handler.removeImage(admin, "registry.mgr", "suse/kea");
            fail("Should throw NoSuchContainerRegistryImageException.");
        }
        catch (NoSuchContainerRegistryImageException e) {
            // expected
            assertNotNull(e.getMessage());
        }
    }

    @Test
    public void testTagWithoutSeriesIsPinnedWhenTrackingIsRequested() {
        // "latest" has no numeric series to follow, so asking to track it can
        // only be honoured by mirroring it as it is. Storing a tracked row with
        // no pattern is rejected by the database.
        int ret = handler.create(admin, "registry.mgr", "registry.suse.com", null);
        assertEquals(1, ret);

        ret = handler.addImage(admin, "registry.mgr", "suse/kea", "latest",
                List.of("amd64"), Boolean.TRUE, null, null);
        assertEquals(1, ret);

        ContainerRegistryImage image = handler.listImages(admin, "registry.mgr").get(0);
        assertEquals("latest", image.getTag());
        assertFalse(image.isTrackLatest(), "a tag without a series cannot be tracked");
        assertNull(image.getTagPattern());
        assertNull(image.getKeepPreviousCount(), "a pinned image keeps no previous tags");
    }

    @Test
    public void testAddedImagePersistsItsArchitectures() {
        // Reading the arches back from the instance that created them proves
        // nothing: setArches() builds the child rows in memory, so the test
        // passes even when no cascade writes them, which left repositories with
        // no architectures and the sync failing with "no architectures are
        // selected". Flush and clear forces the rows to come from the database.
        int ret = handler.create(admin, "registry.mgr", "registry.suse.com", null);
        assertEquals(1, ret);

        ret = handler.addImage(admin, "registry.mgr", "suse/kea", "3.0", List.of("amd64", "arm64"));
        assertEquals(1, ret);

        HibernateFactory.getSession().flush();
        HibernateFactory.getSession().clear();

        ContainerRegistryImage image = handler.listImages(admin, "registry.mgr").get(0);
        assertEquals(Set.of("amd64", "arm64"), image.getArches(),
                "the architecture rows must reach the database with the image");
    }

    @Test
    public void testSyncNow() throws Exception {
        handler.create(admin, "registry.mgr", "registry.suse.com", null);
        ContainerRegistry registry = handler.getDetails(admin, "registry.mgr");

        TaskomaticApi taskomaticMock = mockContext.mock(TaskomaticApi.class);
        mockContext.checking(new Expectations() {{
            oneOf(taskomaticMock).scheduleSingleContainerRegistrySync(with(registry), with(admin));
        }});

        ContainerRegistryHandler mockedHandler = new ContainerRegistryHandler(taskomaticMock);
        assertEquals(1, mockedHandler.syncNow(admin, "registry.mgr"));
    }

    @Test
    public void testSyncNowTaskomaticDown() throws Exception {
        handler.create(admin, "registry.mgr", "registry.suse.com", null);

        TaskomaticApi taskomaticMock = mockContext.mock(TaskomaticApi.class);
        mockContext.checking(new Expectations() {{
            allowing(taskomaticMock).scheduleSingleContainerRegistrySync(with(any(ContainerRegistry.class)),
                    with(any(com.redhat.rhn.domain.user.User.class)));
            will(throwException(new com.redhat.rhn.taskomatic.TaskomaticApiException(new RuntimeException())));
        }});

        ContainerRegistryHandler mockedHandler = new ContainerRegistryHandler(taskomaticMock);
        try {
            mockedHandler.syncNow(admin, "registry.mgr");
            fail("Should throw TaskomaticApiException.");
        }
        catch (com.redhat.rhn.frontend.xmlrpc.TaskomaticApiException e) {
            // expected
        }
    }

    @Test
    public void testScheduleAndUnscheduleSync() throws Exception {
        handler.create(admin, "registry.mgr", "registry.suse.com", null);
        ContainerRegistry registry = handler.getDetails(admin, "registry.mgr");
        String cronExpr = "0 0 2 ? * *";

        TaskomaticApi taskomaticMock = mockContext.mock(TaskomaticApi.class);
        mockContext.checking(new Expectations() {{
            oneOf(taskomaticMock).scheduleContainerRegistrySync(with(registry), with(admin), with(cronExpr));
            oneOf(taskomaticMock).unscheduleContainerRegistrySync(with(registry), with(admin));
        }});

        ContainerRegistryHandler mockedHandler = new ContainerRegistryHandler(taskomaticMock);
        assertEquals(1, mockedHandler.scheduleSync(admin, "registry.mgr", cronExpr));
        assertEquals(1, mockedHandler.scheduleSync(admin, "registry.mgr", ""));
    }

    @Test
    public void testGetSyncSchedule() throws Exception {
        handler.create(admin, "registry.mgr", "registry.suse.com", null);
        ContainerRegistry registry = handler.getDetails(admin, "registry.mgr");
        String cronExpr = "0 0 2 ? * *";

        TaskomaticApi taskomaticMock = mockContext.mock(TaskomaticApi.class);
        mockContext.checking(new Expectations() {{
            oneOf(taskomaticMock).getContainerRegistrySyncSchedule(with(registry), with(admin));
            will(returnValue(cronExpr));
        }});

        ContainerRegistryHandler mockedHandler = new ContainerRegistryHandler(taskomaticMock);
        assertEquals(cronExpr, mockedHandler.getSyncSchedule(admin, "registry.mgr"));
    }

    @Test
    public void testGetSyncScheduleNone() throws Exception {
        handler.create(admin, "registry.mgr", "registry.suse.com", null);
        ContainerRegistry registry = handler.getDetails(admin, "registry.mgr");

        TaskomaticApi taskomaticMock = mockContext.mock(TaskomaticApi.class);
        mockContext.checking(new Expectations() {{
            oneOf(taskomaticMock).getContainerRegistrySyncSchedule(with(registry), with(admin));
            will(returnValue(null));
        }});

        ContainerRegistryHandler mockedHandler = new ContainerRegistryHandler(taskomaticMock);
        assertEquals("", mockedHandler.getSyncSchedule(admin, "registry.mgr"));
    }
}
