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

import com.redhat.rhn.domain.channel.ChannelFilter;

import com.suse.manager.api.ApiResponseSerializer;
import com.suse.manager.api.SerializationBuilder;
import com.suse.manager.api.SerializedApiResponse;

/**
 * Serializer for {@link ChannelFilter}
 *
 * @apidoc.doc
 * #struct_begin("channel filter")
 *   #prop("int", "sortOrder")
 *   #prop("string", "filter")
 *   #prop_desc("string", "flag", "+ for include, - for exclude")
 * #struct_end()
 */
public class ChannelFilterSerializer extends ApiResponseSerializer<ChannelFilter> {

    @Override
    public Class<ChannelFilter> getSupportedClass() {
        return ChannelFilter.class;
    }

    @Override
    public SerializedApiResponse serialize(ChannelFilter src) {
        return new SerializationBuilder()
                .add("sortOrder", src.getSortOrder())
                .add("filter", src.getFilter())
                .add("flag", src.getFlag())
                .build();
    }
}
