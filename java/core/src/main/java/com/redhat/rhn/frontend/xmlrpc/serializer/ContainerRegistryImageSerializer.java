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
package com.redhat.rhn.frontend.xmlrpc.serializer;

import com.redhat.rhn.domain.containerregistry.ContainerRegistryImage;

import com.suse.manager.api.ApiResponseSerializer;
import com.suse.manager.api.SerializationBuilder;
import com.suse.manager.api.SerializedApiResponse;

import java.util.stream.Collectors;

/**
 * ContainerRegistryImageSerializer
 *
 * @apidoc.doc
 * #struct_begin("mirrored repository information")
 *   #prop("string", "repository")
 *   #prop("string", "tag")
 *   #prop_array("string", "arches", "the architectures published for this repository")
 *   #prop("boolean", "trackLatest")
 *   #prop_desc("string", "tagPattern", "empty when the image is pinned to its tag")
 *   #prop_desc("long", "keepPreviousCount",
 *              "number of previous tags kept locally, 0 when the global default applies")
 *   #prop("string", "lastSyncStatus")
 *   #prop("dateTime.iso8601", "lastSyncDate")
 *   #prop("string", "digest")
 *   #prop_desc("long", "sizeBytes", "0 if the last sync failed or never ran")
 *   #prop_desc("string", "errorMessage", "empty if the last sync succeeded or never ran")
 * #struct_end()
 */
public class ContainerRegistryImageSerializer extends ApiResponseSerializer<ContainerRegistryImage> {

    @Override
    public Class<ContainerRegistryImage> getSupportedClass() {
        return ContainerRegistryImage.class;
    }

    @Override
    public SerializedApiResponse serialize(ContainerRegistryImage src) {
        return new SerializationBuilder()
                .add("repository", src.getRepository())
                .add("tag", src.getTag())
                .add("arches", src.getArches().stream().sorted().collect(Collectors.toList()))
                .add("trackLatest", src.isTrackLatest())
                .add("tagPattern", src.getTagPattern() != null ? src.getTagPattern() : "")
                .add("keepPreviousCount",
                        src.getKeepPreviousCount() != null ? src.getKeepPreviousCount() : 0)
                .add("lastSyncStatus", src.getLastSyncStatus() != null ? src.getLastSyncStatus() : "")
                .add("lastSyncDate", src.getLastSyncDate())
                .add("digest", src.getDigest() != null ? src.getDigest() : "")
                .add("sizeBytes", src.getSizeBytes() != null ? src.getSizeBytes() : 0L)
                .add("errorMessage", src.getErrorMessage() != null ? src.getErrorMessage() : "")
                .build();
    }
}
