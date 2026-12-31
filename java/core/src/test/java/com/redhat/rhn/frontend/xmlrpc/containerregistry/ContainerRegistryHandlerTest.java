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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.redhat.rhn.common.hibernate.HibernateFactory;
import com.redhat.rhn.domain.containerregistry.ContainerRegistry;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryFactory;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryImage;
import com.redhat.rhn.domain.containerregistry.ContainerRegistryImageFactory;
import com.redhat.rhn.frontend.xmlrpc.BaseHandlerTestCase;
import com.redhat.rhn.frontend.xmlrpc.InvalidArgsException;
import com.redhat.rhn.frontend.xmlrpc.InvalidParameterException;
import com.redhat.rhn.frontend.xmlrpc.NoSuchContainerRegistryException;
import com.redhat.rhn.frontend.xmlrpc.NoSuchContainerRegistryImageException;
import com.redhat.rhn.taskomatic.TaskomaticApi;
import com.redhat.rhn.testing.ContainerRegistryTestUtils;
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

    private void createRegistry() {
        handler.create(admin, "registry.mgr", "registry.suse.com", null);
    }

    private ContainerRegistryImage reload(String repository) {
        HibernateFactory.getSession().flush();
        HibernateFactory.getSession().clear();
        return ContainerRegistryImageFactory.lookupByRepository(repository).orElseThrow();
    }

    @Test
    public void testCreateAndGetRegistry() {
        assertEquals(1, handler.create(admin, "registry.mgr", "registry.suse.com", null));

        ContainerRegistry registry = handler.getDetails(admin, "registry.mgr");
        assertEquals("registry.mgr", registry.getLabel());
        assertEquals("registry.suse.com", registry.getUri());
        assertNull(registry.getCreds(), "no credentials expected");

        InvalidParameterException e = assertThrows(InvalidParameterException.class,
                () -> handler.create(admin, "registry.mgr", "registry.suse.com", null));
        assertEquals("Container registry already exists.", e.getMessage());
    }

    @Test
    public void testCreateRejectsEmptyLabelAndUri() {
        assertThrows(InvalidParameterException.class, () -> handler.create(admin, "", "registry.suse.com", null));
        assertThrows(InvalidParameterException.class, () -> handler.create(admin, "registry.mgr", "", null));
        assertTrue(ContainerRegistryFactory.lookupByLabel("registry.mgr").isEmpty());
    }

    @Test
    public void testGetDetailsNoSuchRegistry() {
        NoSuchContainerRegistryException e = assertThrows(NoSuchContainerRegistryException.class,
                () -> handler.getDetails(admin, "does-not-exist"));
        TestUtils.assertContains(e.getMessage(), "does-not-exist");
    }

    @Test
    public void testDeleteRegistry() {
        createRegistry();
        assertEquals(1, handler.delete(admin, "registry.mgr"));
        assertThrows(NoSuchContainerRegistryException.class, () -> handler.getDetails(admin, "registry.mgr"));
    }

    @Test
    public void testDeleteDefaultRegistryIsRejected() {
        ContainerRegistry registry = ContainerRegistryTestUtils.createRegistry("registry.default");
        registry.setDefault(true);
        ContainerRegistryFactory.save(registry);

        assertThrows(InvalidParameterException.class, () -> handler.delete(admin, "registry.default"));
        assertTrue(ContainerRegistryFactory.lookupByLabel("registry.default").isPresent());
    }

    @Test
    public void testSetDetails() {
        Map<String, String> creds = new HashMap<>();
        creds.put("username", "admin");
        creds.put("password", "secret");
        handler.create(admin, "registry.mgr", "registry.suse.com", creds);
        assertNotNull(handler.getDetails(admin, "registry.mgr").getCreds(), "credentials expected");

        Map<String, String> details = new HashMap<>();
        details.put("uri", "registry.opensuse.org");
        details.put("username", "");
        assertEquals(1, handler.setDetails(admin, "registry.mgr", details));

        ContainerRegistry registry = handler.getDetails(admin, "registry.mgr");
        assertEquals("registry.opensuse.org", registry.getUri());
        assertNull(registry.getCreds(), "credentials should have been unset");
    }

    @Test
    public void testSetDetailsRejectsUnknownKey() {
        createRegistry();
        assertThrows(InvalidArgsException.class,
                () -> handler.setDetails(admin, "registry.mgr", Map.of("label", "other")));
        assertEquals("registry.suse.com", handler.getDetails(admin, "registry.mgr").getUri());
    }

    @Test
    public void testAddListRemoveImage() {
        createRegistry();
        assertEquals(1, handler.addImage(admin, "registry.mgr", "suse/kea", "3.0", List.of("amd64")));

        InvalidParameterException e = assertThrows(InvalidParameterException.class,
                () -> handler.addImage(admin, "registry.mgr", "suse/kea", "3.1", List.of("amd64")));
        assertEquals("This repository is already mirrored from registry 'registry.mgr'.", e.getMessage());

        List<ContainerRegistryImage> images = handler.listImages(admin, "registry.mgr");
        assertEquals(1, images.size());
        assertEquals("suse/kea", images.get(0).getRepository());
        assertEquals("3.0", images.get(0).getTag());
        assertEquals(Set.of("amd64"), images.get(0).getArches());
        assertFalse(images.get(0).getAutoSync());

        assertEquals(1, handler.removeImage(admin, "registry.mgr", "suse/kea"));
        assertTrue(handler.listImages(admin, "registry.mgr").isEmpty());

        assertThrows(NoSuchContainerRegistryImageException.class,
                () -> handler.removeImage(admin, "registry.mgr", "suse/kea"));
    }

    @Test
    public void testDuplicateRepositoryOnSecondRegistryIsRejected() {
        createRegistry();
        handler.create(admin, "registry.other", "registry.opensuse.org", null);
        handler.addImage(admin, "registry.mgr", "suse/kea", "3.0", List.of("amd64"));

        InvalidParameterException e = assertThrows(InvalidParameterException.class,
                () -> handler.addImage(admin, "registry.other", "suse/kea", "3.0", List.of("amd64")));
        TestUtils.assertContains(e.getMessage(), "registry.mgr");
        assertTrue(handler.listImages(admin, "registry.other").isEmpty());
    }

    @Test
    public void testRemoveImageOfAnotherRegistryIsRejected() {
        createRegistry();
        handler.create(admin, "registry.other", "registry.opensuse.org", null);
        handler.addImage(admin, "registry.mgr", "suse/kea", "3.0", List.of("amd64"));

        assertThrows(NoSuchContainerRegistryImageException.class,
                () -> handler.removeImage(admin, "registry.other", "suse/kea"));
        assertEquals(1, handler.listImages(admin, "registry.mgr").size());
    }

    @Test
    public void testTagWithoutSeriesIsPinnedWhenTrackingIsRequested() {
        createRegistry();
        handler.addImage(admin, "registry.mgr", "suse/kea", "latest",
                List.of("amd64"), Boolean.TRUE, null, null);

        ContainerRegistryImage image = reload("suse/kea");
        assertEquals("latest", image.getTag());
        assertFalse(image.isTrackLatest(), "a tag without a series cannot be tracked");
        assertNull(image.getTagPattern());
        assertNull(image.getKeepPreviousCount());
    }

    @Test
    public void testPinnedImageDropsTagPatternAndKeepCount() {
        createRegistry();
        handler.addImage(admin, "registry.mgr", "suse/kea", "3.0",
                List.of("amd64"), Boolean.FALSE, "^3\\.0\\.\\d+$", 5);

        ContainerRegistryImage image = reload("suse/kea");
        assertFalse(image.isTrackLatest());
        assertNull(image.getTagPattern(), "the database rejects a pinned image with a pattern");
        assertNull(image.getKeepPreviousCount());
    }

    @Test
    public void testAddImageRejectsInvalidTagPattern() {
        createRegistry();
        assertThrows(InvalidParameterException.class, () -> handler.addImage(admin, "registry.mgr",
                "suse/kea", "3.0", List.of("amd64"), Boolean.TRUE, "([", null));
        assertTrue(handler.listImages(admin, "registry.mgr").isEmpty());
    }

    @Test
    public void testExplicitTagPatternIsStoredAsGiven() {
        createRegistry();
        handler.addImage(admin, "registry.mgr", "suse/kea", "3.0",
                List.of("amd64"), Boolean.TRUE, "^3\\.\\d+$", null);

        ContainerRegistryImage image = reload("suse/kea");
        assertTrue(image.isTrackLatest());
        assertEquals("^3\\.\\d+$", image.getTagPattern());
    }

    @Test
    public void testKeepPreviousCount() {
        createRegistry();
        handler.addImage(admin, "registry.mgr", "suse/a", "3.0", List.of("amd64"), Boolean.TRUE, null, 3);
        handler.addImage(admin, "registry.mgr", "suse/b", "3.0", List.of("amd64"), Boolean.TRUE, null, -1);
        handler.addImage(admin, "registry.mgr", "suse/c", "3.0", List.of("amd64"), Boolean.FALSE, null, 3);

        assertEquals(3, reload("suse/a").getKeepPreviousCount());
        assertNull(reload("suse/b").getKeepPreviousCount());
        assertNull(reload("suse/c").getKeepPreviousCount());
    }

    @Test
    public void testAddedImagePersistsItsArchitectures() {
        createRegistry();
        handler.addImage(admin, "registry.mgr", "suse/kea", "3.0", List.of("amd64", "arm64"));

        // read back from the database: the child rows must be cascaded with the image
        assertEquals(Set.of("amd64", "arm64"), reload("suse/kea").getArches());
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
        assertThrows(com.redhat.rhn.frontend.xmlrpc.TaskomaticApiException.class,
                () -> mockedHandler.syncNow(admin, "registry.mgr"));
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
