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

INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.containerregistry.create', 'W', 'Create a new container registry')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.containerregistry.delete', 'W', 'Delete a container registry')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.containerregistry.get_details', 'R', 'Get details of a container registry')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.containerregistry.list_registries', 'R', 'List available container registries')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.containerregistry.set_details', 'W', 'Set details of a container registry')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.containerregistry.add_mirror', 'W', 'Add a repository to mirror from a container registry')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.containerregistry.list_mirrors', 'R', 'List repositories mirrored from a container registry')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.containerregistry.remove_mirror', 'W', 'Stop mirroring a repository')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.containerregistry.sync_now', 'W', 'Trigger immediate synchronization of a container registry')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.containerregistry.schedule_sync', 'W', 'Schedule periodic synchronization of a container registry')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.containerregistry.get_sync_schedule', 'R', 'Get the synchronization schedule of a container registry')
    ON CONFLICT (namespace, access_mode) DO NOTHING;

INSERT INTO access.accessGroupNamespace
    SELECT ag.id, ns.id
    FROM access.accessGroup ag, access.namespace ns
    WHERE ag.label = 'channel_admin'
    AND ns.namespace IN (
        'api.containerregistry.add_mirror',
        'api.containerregistry.create',
        'api.containerregistry.delete',
        'api.containerregistry.get_details',
        'api.containerregistry.get_sync_schedule',
        'api.containerregistry.list_mirrors',
        'api.containerregistry.list_registries',
        'api.containerregistry.remove_mirror',
        'api.containerregistry.schedule_sync',
        'api.containerregistry.set_details',
        'api.containerregistry.sync_now'
    )
    ON CONFLICT DO NOTHING;

INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('com.redhat.rhn.frontend.xmlrpc.containerregistry.ContainerRegistryHandler.create', '/manager/api/containerregistry/create', 'POST', 'A', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('com.redhat.rhn.frontend.xmlrpc.containerregistry.ContainerRegistryHandler.delete', '/manager/api/containerregistry/delete', 'POST', 'A', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('com.redhat.rhn.frontend.xmlrpc.containerregistry.ContainerRegistryHandler.getDetails', '/manager/api/containerregistry/getDetails', 'GET', 'A', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('com.redhat.rhn.frontend.xmlrpc.containerregistry.ContainerRegistryHandler.listRegistries', '/manager/api/containerregistry/listRegistries', 'GET', 'A', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('com.redhat.rhn.frontend.xmlrpc.containerregistry.ContainerRegistryHandler.setDetails', '/manager/api/containerregistry/setDetails', 'POST', 'A', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('com.redhat.rhn.frontend.xmlrpc.containerregistry.ContainerRegistryHandler.syncNow', '/manager/api/containerregistry/syncNow', 'POST', 'A', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('com.redhat.rhn.frontend.xmlrpc.containerregistry.ContainerRegistryHandler.scheduleSync', '/manager/api/containerregistry/scheduleSync', 'POST', 'A', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('com.redhat.rhn.frontend.xmlrpc.containerregistry.ContainerRegistryHandler.getSyncSchedule', '/manager/api/containerregistry/getSyncSchedule', 'GET', 'A', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('com.redhat.rhn.frontend.xmlrpc.containerregistry.ContainerRegistryHandler.addMirror', '/manager/api/containerregistry/addMirror', 'POST', 'A', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('com.redhat.rhn.frontend.xmlrpc.containerregistry.ContainerRegistryHandler.listMirrors', '/manager/api/containerregistry/listMirrors', 'GET', 'A', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('com.redhat.rhn.frontend.xmlrpc.containerregistry.ContainerRegistryHandler.removeMirror', '/manager/api/containerregistry/removeMirror', 'POST', 'A', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;

INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.containerregistry.create' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/containerregistry/create' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.containerregistry.delete' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/containerregistry/delete' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.containerregistry.get_details' AND ns.access_mode = 'R'
    AND ep.endpoint = '/manager/api/containerregistry/getDetails' AND ep.http_method = 'GET'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.containerregistry.list_registries' AND ns.access_mode = 'R'
    AND ep.endpoint = '/manager/api/containerregistry/listRegistries' AND ep.http_method = 'GET'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.containerregistry.set_details' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/containerregistry/setDetails' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.containerregistry.sync_now' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/containerregistry/syncNow' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.containerregistry.schedule_sync' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/containerregistry/scheduleSync' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.containerregistry.get_sync_schedule' AND ns.access_mode = 'R'
    AND ep.endpoint = '/manager/api/containerregistry/getSyncSchedule' AND ep.http_method = 'GET'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.containerregistry.add_mirror' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/containerregistry/addMirror' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.containerregistry.list_mirrors' AND ns.access_mode = 'R'
    AND ep.endpoint = '/manager/api/containerregistry/listMirrors' AND ep.http_method = 'GET'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.containerregistry.remove_mirror' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/containerregistry/removeMirror' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;
