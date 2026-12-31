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

import com.redhat.rhn.domain.containerregistry.ContainerRegistry;

import com.suse.manager.api.ApiResponseSerializer;
import com.suse.manager.api.SerializationBuilder;
import com.suse.manager.api.SerializedApiResponse;

/**
 * ContainerRegistrySerializer
 *
 * @apidoc.doc
 * #struct_begin("container registry information")
 *   #prop("string", "label")
 *   #prop("string", "uri")
 *   #prop("boolean", "hasCredentials")
 *   #prop("string", "username")
 * #struct_end()
 */
public class ContainerRegistrySerializer extends ApiResponseSerializer<ContainerRegistry> {

    @Override
    public Class<ContainerRegistry> getSupportedClass() {
        return ContainerRegistry.class;
    }

    @Override
    public SerializedApiResponse serialize(ContainerRegistry src) {
        return new SerializationBuilder()
                .add("label", src.getLabel())
                .add("uri", src.getUri())
                .add("isDefault", src.isDefault())
                .add("hasCredentials", src.getCreds() != null)
                .add("username", src.getCreds() != null ? src.getCreds().getUsername() : "")
                .build();
    }
}
