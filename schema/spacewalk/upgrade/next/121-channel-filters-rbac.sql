--
-- Copyright (c) 2026 SUSE LLC
--
-- This software is licensed to you under the GNU General Public License,
-- version 2 (GPLv2). There is NO WARRANTY for this software, express or
-- implied, including the implied warranties of MERCHANTABILITY or FITNESS
-- FOR A PARTICULAR PURPOSE. You should have received a copy of GPLv2
-- along with this software; if not, see
-- http://www.gnu.org/licenses/old-licenses/gpl-2.0.txt.
--
-- SPDX-License-Identifier: GPL-2.0-only
--

-- RBAC endpoints for the channel level package filters

INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.channel.software.listChannelFilters', 'R', 'List the package filters defined at channel level.')
    ON CONFLICT (namespace, access_mode) DO NOTHING;

INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('com.redhat.rhn.frontend.xmlrpc.channel.software.ChannelSoftwareHandler.listChannelFilters',
            '/manager/api/channel/software/listChannelFilters', 'GET', 'A', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;

INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.channel.software.listChannelFilters' AND ns.access_mode = 'R'
    AND ep.endpoint = '/manager/api/channel/software/listChannelFilters' AND ep.http_method = 'GET'
    ON CONFLICT DO NOTHING;

INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.channel.software.setChannelFilters', 'W', 'Replace the package filters defined at channel level.')
    ON CONFLICT (namespace, access_mode) DO NOTHING;

INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('com.redhat.rhn.frontend.xmlrpc.channel.software.ChannelSoftwareHandler.setChannelFilters',
            '/manager/api/channel/software/setChannelFilters', 'POST', 'A', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;

INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.channel.software.setChannelFilters' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/channel/software/setChannelFilters' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;

INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.channel.software.clearChannelFilters', 'W', 'Remove the package filters defined at channel level.')
    ON CONFLICT (namespace, access_mode) DO NOTHING;

INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('com.redhat.rhn.frontend.xmlrpc.channel.software.ChannelSoftwareHandler.clearChannelFilters',
            '/manager/api/channel/software/clearChannelFilters', 'POST', 'A', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;

INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.channel.software.clearChannelFilters' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/channel/software/clearChannelFilters' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;

-- assign the namespaces to the channel admin group
INSERT INTO access.accessGroupNamespace
    SELECT ag.id, ns.id
    FROM access.accessGroup ag, access.namespace ns
    WHERE ag.label = 'channel_admin'
    AND ns.namespace IN (
        'api.channel.software.listChannelFilters',
        'api.channel.software.setChannelFilters',
        'api.channel.software.clearChannelFilters'
    )
    ON CONFLICT DO NOTHING;
