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
    VALUES ('api.admin.containerregistry.list_images', 'R', 'List mirrored repositories in the Setup Wizard')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.admin.containerregistry.add_image', 'W', 'Add a mirrored repository in the Setup Wizard')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.admin.containerregistry.remove_image', 'W', 'Remove a mirrored repository in the Setup Wizard')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.admin.containerregistry.sync_images', 'W',
        'Trigger an immediate sync of specific mirrored repositories in the Setup Wizard')
    ON CONFLICT (namespace, access_mode) DO NOTHING;
INSERT INTO access.namespace (namespace, access_mode, description)
    VALUES ('api.admin.containerregistry.set_auto_sync', 'W',
        'Enroll or remove a mirrored repository from the nightly sync in the Setup Wizard')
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
    VALUES ('', '/manager/api/admin/containerregistry/:id/images', 'GET', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/api/admin/containerregistry/:id/images/add', 'POST', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/api/admin/containerregistry/:id/images/remove', 'POST', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/api/admin/containerregistry/:id/images/sync', 'POST', 'W', True)
    ON CONFLICT (endpoint, http_method) DO NOTHING;
INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
    VALUES ('', '/manager/api/admin/containerregistry/:id/images/auto-sync/:imageId', 'POST', 'W', True)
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
    WHERE ns.namespace = 'api.admin.containerregistry.list_images' AND ns.access_mode = 'R'
    AND ep.endpoint = '/manager/api/admin/containerregistry/:id/images' AND ep.http_method = 'GET'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.admin.containerregistry.add_image' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/admin/containerregistry/:id/images/add' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.admin.containerregistry.remove_image' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/admin/containerregistry/:id/images/remove' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.admin.containerregistry.sync_images' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/admin/containerregistry/:id/images/sync' AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;
INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
    SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
    WHERE ns.namespace = 'api.admin.containerregistry.set_auto_sync' AND ns.access_mode = 'W'
    AND ep.endpoint = '/manager/api/admin/containerregistry/:id/images/auto-sync/:imageId'
    AND ep.http_method = 'POST'
    ON CONFLICT DO NOTHING;

-- No access.accessGroupNamespace grants: like the other Setup Wizard pages,
-- these are reserved for satellite administrators, who bypass namespace
-- checks. Container registries are global, so no other role may reach them.
