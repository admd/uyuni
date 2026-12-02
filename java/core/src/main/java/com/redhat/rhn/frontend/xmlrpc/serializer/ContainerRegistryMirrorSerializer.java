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

import com.redhat.rhn.domain.containerregistry.ContainerRegistryMirror;

import com.suse.manager.api.ApiResponseSerializer;
import com.suse.manager.api.SerializationBuilder;
import com.suse.manager.api.SerializedApiResponse;

/**
 * ContainerRegistryMirrorSerializer
 *
 * @apidoc.doc
 * #struct_begin("mirrored repository information")
 *   #prop("string", "repository")
 *   #prop("string", "tag")
 *   #prop("string", "arch")
 *   #prop("string", "lastSyncStatus")
 *   #prop("dateTime.iso8601", "lastSyncDate")
 *   #prop("string", "digest")
 *   #prop_desc("long", "sizeBytes", "0 if the last sync failed or never ran")
 *   #prop_desc("string", "errorMessage", "empty if the last sync succeeded or never ran")
 * #struct_end()
 */
public class ContainerRegistryMirrorSerializer extends ApiResponseSerializer<ContainerRegistryMirror> {

    @Override
    public Class<ContainerRegistryMirror> getSupportedClass() {
        return ContainerRegistryMirror.class;
    }

    @Override
    public SerializedApiResponse serialize(ContainerRegistryMirror src) {
        return new SerializationBuilder()
                .add("repository", src.getRepository())
                .add("tag", src.getTag())
                .add("arch", src.getArch())
                .add("lastSyncStatus", src.getLastSyncStatus() != null ? src.getLastSyncStatus() : "")
                .add("lastSyncDate", src.getLastSyncDate())
                .add("digest", src.getDigest() != null ? src.getDigest() : "")
                .add("sizeBytes", src.getSizeBytes() != null ? src.getSizeBytes() : 0L)
                .add("errorMessage", src.getErrorMessage() != null ? src.getErrorMessage() : "")
                .build();
    }
}
