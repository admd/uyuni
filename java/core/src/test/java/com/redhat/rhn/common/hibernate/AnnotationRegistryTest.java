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
package com.redhat.rhn.common.hibernate;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import jakarta.persistence.Entity;

/**
 * Verifies that every JPA entity is listed in {@link AnnotationRegistry}.
 *
 * <p>Hibernate only knows the entities that registry lists. Forgetting to add
 * one compiles cleanly and only fails at runtime, with an
 * <em>UnknownEntityException</em> as soon as a query names the entity, which is
 * exactly the kind of mistake this test catches.</p>
 */
public class AnnotationRegistryTest {

    /** Packages searched for entities. */
    private static final List<String> DOMAIN_PACKAGES = List.of(
            "com.redhat.rhn.domain",
            "com.suse.manager"
    );

    @Test
    public void testEveryEntityIsRegistered() throws Exception {
        Set<Class<?>> registered = new HashSet<>(AnnotationRegistry.getAnnotationClasses());

        List<Class<?>> unregistered = new ArrayList<>();
        for (Class<?> candidate : findEntityClasses()) {
            if (!registered.contains(candidate)) {
                unregistered.add(candidate);
            }
        }

        assertTrue(
                unregistered.isEmpty(),
                "These @Entity classes are missing from AnnotationRegistry.getAnnotationClasses(): " +
                        unregistered
        );
    }

    private List<Class<?>> findEntityClasses() throws IOException, URISyntaxException {
        List<Class<?>> result = new ArrayList<>();
        for (String packageName : DOMAIN_PACKAGES) {
            for (String className : classNamesIn(packageName)) {
                Class<?> candidate = loadClass(className);
                if (candidate != null && candidate.isAnnotationPresent(Entity.class)) {
                    result.add(candidate);
                }
            }
        }
        return result;
    }

    private List<String> classNamesIn(String packageName) throws IOException, URISyntaxException {
        String packagePath = packageName.replace('.', '/');
        URL root = Thread.currentThread().getContextClassLoader().getResource(packagePath);
        if (root == null) {
            // The package is not on this classpath; nothing to check.
            return List.of();
        }

        Path packageRoot = Path.of(root.toURI());
        List<String> names = new ArrayList<>();
        try (Stream<Path> files = Files.walk(packageRoot)) {
            for (Path file : (Iterable<Path>) files.filter(Files::isRegularFile)::iterator) {
                String relative = packageRoot.relativize(file).toString();
                if (!relative.endsWith(".class")) {
                    continue;
                }
                String className = packageName + "." +
                        relative.replace(File.separatorChar, '.').replace('/', '.')
                                .replaceAll("\\.class$", "");
                names.add(className);
            }
        }
        return names;
    }

    private Class<?> loadClass(String className) {
        // Anonymous and local classes in the middle of a name cannot be loaded
        // this way and are never entities.
        if (className.contains("$")) {
            return null;
        }
        try {
            return Class.forName(className, false, Thread.currentThread().getContextClassLoader());
        }
        catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }
}
