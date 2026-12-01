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

-- RBAC catalog entries for the Container Registries Setup Wizard web pages and
-- their JSON API bridge (com.suse.manager.webui.controllers.ContainerRegistryController).
-- This is distinct from the api.containerregistry.* namespaces added in
-- 102-add-container-registry-rbac.sql, which cover the XML-RPC ContainerRegistryHandler.

INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.admin.containerregistry.list', 'R', 'List container registries in the Setup Wizard')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.admin.containerregistry.get_details', 'R', 'Get details of a container registry in the Setup Wizard')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.admin.containerregistry.create', 'W', 'Create a container registry in the Setup Wizard')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.admin.containerregistry.update', 'W', 'Update a container registry in the Setup Wizard')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.admin.containerregistry.delete', 'W', 'Delete container registries in the Setup Wizard')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.admin.containerregistry.list_mirrors', 'R', 'List mirrored repositories in the Setup Wizard')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.admin.containerregistry.add_mirror', 'W', 'Add a mirrored repository in the Setup Wizard')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.admin.containerregistry.remove_mirror', 'W', 'Remove a mirrored repository in the Setup Wizard')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.admin.containerregistry.sync_now', 'W', 'Trigger a container registry sync in the Setup Wizard')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.admin.containerregistry.get_schedule', 'R', 'Get a container registry sync schedule in the Setup Wizard')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.admin.containerregistry.set_schedule', 'W', 'Set a container registry sync schedule in the Setup Wizard')
    ON CONFLICT (namespace, access_mode) DO NOTHING;

INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/admin/setup/containerregistry', 'GET', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/admin/setup/containerregistry/create', 'GET', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/admin/setup/containerregistry/edit/:id', 'GET', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/admin/setup/containerregistry/view/:id', 'GET', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;

INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/api/admin/containerregistry', 'GET', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/api/admin/containerregistry/:id', 'GET', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/api/admin/containerregistry/create', 'POST', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/api/admin/containerregistry/update/:id', 'POST', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/api/admin/containerregistry/delete', 'POST', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/api/admin/containerregistry/:id/mirrors', 'GET', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/api/admin/containerregistry/:id/mirrors/add', 'POST', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/api/admin/containerregistry/:id/mirrors/remove', 'POST', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/api/admin/containerregistry/:id/sync', 'POST', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/api/admin/containerregistry/:id/schedule', 'GET', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/api/admin/containerregistry/:id/schedule', 'POST', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;

-- Page views share the generic admin.config namespace, like the other Setup Wizard
-- pages (Products, PAYG Connections).
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'admin.config' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/admin/setup/containerregistry' AND ep.http_method = 'GET'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'admin.config' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/admin/setup/containerregistry/create' AND ep.http_method = 'GET'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'admin.config' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/admin/setup/containerregistry/edit/:id' AND ep.http_method = 'GET'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'admin.config' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/admin/setup/containerregistry/view/:id' AND ep.http_method = 'GET'
    ON CONFLICT DO NOTHING;

-- JSON API bridge endpoints get their own dedicated namespace per action, like PAYG
-- Connections' api.admin.payg.* namespaces.
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.admin.containerregistry.list' AND ns.access_mode = 'R'
    AND ep.endpoint = '/manager/api/admin/containerregistry' AND ep.http_method = 'GET'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.admin.containerregistry.get_details' AND ns.access_mode = 'R'
    AND ep.endpoint = '/manager/api/admin/containerregistry/:id' AND ep.http_method = 'GET'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.admin.containerregistry.create' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/admin/containerregistry/create' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.admin.containerregistry.update' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/admin/containerregistry/update/:id' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.admin.containerregistry.delete' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/admin/containerregistry/delete' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.admin.containerregistry.list_mirrors' AND ns.access_mode = 'R'
    AND ep.endpoint = '/manager/api/admin/containerregistry/:id/mirrors' AND ep.http_method = 'GET'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.admin.containerregistry.add_mirror' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/admin/containerregistry/:id/mirrors/add' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.admin.containerregistry.remove_mirror' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/admin/containerregistry/:id/mirrors/remove' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.admin.containerregistry.sync_now' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/admin/containerregistry/:id/sync' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.admin.containerregistry.get_schedule' AND ns.access_mode = 'R'
    AND ep.endpoint = '/manager/api/admin/containerregistry/:id/schedule' AND ep.http_method = 'GET'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.admin.containerregistry.set_schedule' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/admin/containerregistry/:id/schedule' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;

-- No access.accessGroupNamespace grants: like admin.config and PAYG's api.admin.payg.*
-- namespaces, these are not delegated to any custom role by default. The built-in
-- satellite/org admin role checks in ContainerRegistryController itself (withOrgAdmin /
-- withProductAdmin) are the actual enforcement.
