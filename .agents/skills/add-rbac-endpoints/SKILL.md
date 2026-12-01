---
name: add-rbac-endpoints
description: Register RBAC namespaces/endpoints for a new or changed XML-RPC handler or web/JSON API, for both fresh installations and upgrades of an existing instance. Use when adding API methods, web pages, or JSON API routes that need access control.
---

# Adding RBAC endpoints (fresh install + upgrade)

RBAC data (`access.namespace`, `access.accessGroupNamespace`,
`access.endpoint`, `access.endpointNamespace`) lives in **two places that
must both be updated**:

1. `schema/spacewalk/common/data/*.sql` — seed data loaded only on a
   **fresh install**.
2. `schema/spacewalk/upgrade/next/*.sql` — an idempotent script applied to
   **every existing instance** on upgrade.

It is easy to add only (1) and forget (2): the feature then works on a new
install but an upgraded instance never gets the grant (or the admin role
check silently fails because the endpoint row doesn't exist). Always do
both in the same change.

## 1. Fresh-install seed data (`schema/spacewalk/common/data/`)

Four files, one `INSERT ... ON CONFLICT ... DO NOTHING;` statement per row
(this is the current convention; older bulk multi-row `VALUES (...), (...)`
statements earlier in these files predate it — follow the one-row-per-
statement style for new entries, not the old bulk style):

- `namespace.sql` — one row per `(namespace, access_mode)` pair, `access_mode`
  is `'R'` or `'W'`. Group new entries under a `-- Namespace: <name>` comment,
  alongside other namespaces alphabetically if there's an obvious spot.
  ```sql
  INSERT INTO access.namespace (namespace, access_mode, description)
      VALUES ('api.foo.bar', 'W', 'Do the thing')
      ON CONFLICT (namespace, access_mode) DO NOTHING;
  ```
- `accessGroupNamespace.sql` — grants a namespace to a built-in access
  group (e.g. `channel_admin`, `org_admin`). For XML-RPC handlers reusing an
  existing group's category (e.g. a content-sync feature under
  `channel_admin`), add one `IN (...)` block listing every new namespace:
  ```sql
  -- Namespace: foo
  -- Permit to channel_admin
  INSERT INTO access.accessGroupNamespace
      SELECT ag.id, ns.id
      FROM access.accessGroup ag, access.namespace ns
      WHERE ag.label = 'channel_admin'
      AND ns.namespace IN ('api.foo.bar', 'api.foo.baz')
      ON CONFLICT DO NOTHING;
  ```
  Admin-only web/JSON-API namespaces (modeled on `admin.config` or
  `api.admin.payg.*`) are often **not** granted to any custom role here at
  all — the controller's own `withOrgAdmin`/`withProductAdmin` checks are
  the real enforcement, and no `accessGroupNamespace` rows exist for them.
  Check how a similar existing feature (e.g. PAYG Connections, Setup
  Wizard Products) does it before deciding.
- `endpoint.sql` — one row per concrete HTTP method + path. For XML-RPC,
  `class_method` is the full handler method
  (`com.redhat.rhn.frontend.xmlrpc.<pkg>.<Handler>.<method>`), `scope` is
  `'A'` (API). For web pages / JSON API routes, `class_method` is usually
  `''` and `scope` is `'W'` (web):
  ```sql
  INSERT INTO access.endpoint (class_method, endpoint, http_method, scope, auth_required)
      VALUES ('com.redhat.rhn.frontend.xmlrpc.foo.FooHandler.bar', '/manager/api/foo/bar', 'POST', 'A', True)
      ON CONFLICT (endpoint, http_method) DO NOTHING;
  ```
- `endpointNamespace.sql` — links each endpoint row to its namespace row by
  value (not by hardcoded id, since ids differ per install):
  ```sql
  INSERT INTO access.endpointNamespace (namespace_id, endpoint_id)
      SELECT ns.id, ep.id FROM access.namespace ns, access.endpoint ep
      WHERE ns.namespace = 'api.foo.bar' AND ns.access_mode = 'W'
      AND ep.endpoint = '/manager/api/foo/bar' AND ep.http_method = 'POST'
      ON CONFLICT DO NOTHING;
  ```

## 2. Upgrade script (`schema/spacewalk/upgrade/next/`)

Create one new numbered file (next free number after the highest existing
one in that directory, e.g. `104-add-foo-rbac.sql`) containing **the same
four kinds of statements**, copy-pasted from what you just added to
`common/data/`. Do not reference `common/data/*.sql` from here — the two
locations are independent and must both contain the literal INSERT
statements. Per `schema/spacewalk/upgrade/next/README.md`, scripts here are
re-applied on every server start, so every statement must already be
idempotent (`ON CONFLICT ... DO NOTHING`), which the pattern above already
satisfies.

Look at a prior commit that did exactly this (e.g. `104-rbac-server-settings.sql`
or `102-add-container-registry-rbac.sql`) as a template for file header and
ordering: namespaces first, then the accessGroupNamespace grant, then
endpoints, then endpointNamespace links — same order as in `common/data/`.

## Verification

- The two locations should define the *same* namespaces/endpoints/grants;
  diff them against each other if in doubt:
  ```bash
  grep -o "'api\.foo\.[a-z_]*'" schema/spacewalk/common/data/namespace.sql | sort -u
  grep -o "'api\.foo\.[a-z_]*'" schema/spacewalk/upgrade/next/1*-add-foo-rbac.sql | sort -u
  ```
- `make -C schema/spacewalk/postgres main` regenerates `main.sql` from the
  `common/` sources — run it if validating a fresh-install path end to end
  (note: this can fail in some sandboxes for unrelated environment reasons;
  confirm with a real build/CI if it fails locally).
- On a real or test instance, confirm both paths independently: a fresh
  schema load picks up the `common/data/` rows, and `spacewalk-schema-upgrade`
  against an existing database applies the `upgrade/next/` script and grants
  the same access.
