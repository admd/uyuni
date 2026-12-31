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

import com.redhat.rhn.common.hibernate.HibernateFactory;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Creates the container registry configuration suggested by the product.
 *
 * <p>The suggestions come from a static JSON manifest shipped with the
 * product, so every installation starts with the registries and images a
 * typical server needs instead of an empty list.</p>
 *
 * <p>Seeding is insert-only and idempotent: an existing registry or image is
 * never modified or removed. A suggestion the administrator deleted therefore
 * reappears after the next start, but always disabled, so it can never start
 * synchronizing without being asked to.</p>
 */
public class ContainerRegistrySeeder {

    private static final Logger LOG = LogManager.getLogger(ContainerRegistrySeeder.class);

    /** Manifest shipped with the product. */
    public static final Path DEFAULT_MANIFEST =
            Path.of("/usr/share/susemanager/scc/container_registry_defaults.json");

    private final Path manifest;
    private final Gson gson = new Gson();

    /**
     * Use the manifest shipped with the product.
     */
    public ContainerRegistrySeeder() {
        this(DEFAULT_MANIFEST);
    }

    /**
     * Use a specific manifest, for tests.
     * @param manifestIn the manifest to read
     */
    public ContainerRegistrySeeder(Path manifestIn) {
        this.manifest = manifestIn;
    }

    /**
     * Create every registry and suggested image that does not exist yet.
     *
     * @return the number of created images
     */
    public int seed() {
        Optional<Manifest> parsed = readManifest();
        if (parsed.isEmpty()) {
            return 0;
        }

        int created = 0;
        for (RegistryEntry entry : parsed.get().registries) {
            created += seedRegistry(entry);
        }

        if (created > 0) {
            LOG.info("Created {} suggested container registry image(s)", created);
        }
        return created;
    }

    private int seedRegistry(RegistryEntry entry) {
        ContainerRegistry registry = ContainerRegistryFactory.lookupByLabel(entry.label)
                .orElseGet(() -> createRegistry(entry));

        int created = 0;
        for (ImageEntry image : entry.images) {
            if (ContainerRegistryImageFactory
                    .lookupByRepository(image.repository)
                    .isPresent()) {
                continue;
            }
            createImage(registry, image);
            created++;
        }
        return created;
    }

    private ContainerRegistry createRegistry(RegistryEntry entry) {
        LOG.info("Creating suggested container registry {}", entry.label);

        ContainerRegistry registry = new ContainerRegistry();
        registry.setLabel(entry.label);
        registry.setUri(entry.uri);
        registry.setDefault(entry.isDefault);
        ContainerRegistryFactory.save(registry);
        HibernateFactory.getSession().flush();
        return registry;
    }

    private void createImage(ContainerRegistry registry, ImageEntry entry) {
        // Suggestions are never enrolled automatically: the administrator turns
        // automatic synchronization on for the images they actually need.
        String pattern = ContainerRegistryImage.tagPatternFor(entry.tag, true);

        ContainerRegistryImage image = new ContainerRegistryImage();
        image.setRegistry(registry);
        image.setRepository(entry.repository);
        image.setArches(entry.architectures == null || entry.architectures.isEmpty() ?
                Set.of("amd64") : new HashSet<>(entry.architectures));
        image.setTag(entry.tag);
        image.setAutoSync(false);
        // A tag without a numeric series (e.g. "latest") cannot be tracked, so
        // it is mirrored as it is.
        image.setTrackLatest(pattern != null);
        image.setTagPattern(pattern);
        ContainerRegistryImageFactory.save(image);
    }

    private Optional<Manifest> readManifest() {
        if (!Files.isReadable(manifest)) {
            LOG.debug("No container registry manifest at {}", manifest);
            return Optional.empty();
        }

        try (Reader reader = Files.newBufferedReader(manifest, StandardCharsets.UTF_8)) {
            Manifest parsed = gson.fromJson(reader, Manifest.class);
            if (parsed == null || parsed.registries == null) {
                LOG.warn("Ignoring empty container registry manifest {}", manifest);
                return Optional.empty();
            }
            return Optional.of(parsed);
        }
        catch (IOException | RuntimeException e) {
            // A broken manifest must never prevent the server from starting.
            LOG.error("Unable to read the container registry manifest {}", manifest, e);
            return Optional.empty();
        }
    }

    /** The manifest document. */
    protected static class Manifest {
        private int version;
        private List<RegistryEntry> registries = new ArrayList<>();
    }

    /** A registry suggested by the product. */
    protected static class RegistryEntry {
        private String label;
        private String uri;
        @SerializedName("isDefault")
        private boolean isDefault;
        private List<ImageEntry> images = new ArrayList<>();
    }

    /** An image suggested by the product. */
    protected static class ImageEntry {
        private String repository;
        private List<String> architectures = new ArrayList<>();
        private String tag;
    }
}
