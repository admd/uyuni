#!/usr/bin/env python
# pylint: disable=missing-module-docstring,missing-function-docstring
# -*- coding: utf-8 -*-
#
# Copyright (c) 2026 SUSE LLC
#
# This software is licensed to you under the GNU General Public License,
# version 2 (GPLv2). There is NO WARRANTY for this software, express or
# implied, including the implied warranties of MERCHANTABILITY or FITNESS
# FOR A PARTICULAR PURPOSE. You should have received a copy of GPLv2
# along with this software; if not, see
# http://www.gnu.org/licenses/old-licenses/gpl-2.0.txt.
#
# SPDX-License-Identifier: GPL-2.0-only
#

import base64
import importlib
import importlib.machinery
import importlib.util
import inspect
import json
import os
import unittest
from unittest.mock import MagicMock, Mock, patch

import spacewalk.satellite_tools


def _load_source(modname, file_path):
    loader = importlib.machinery.SourceFileLoader(modname, file_path)
    spec = importlib.util.spec_from_file_location(modname, file_path, loader=loader)
    module = importlib.util.module_from_spec(spec)
    loader.exec_module(module)
    return module


def _encode(password):
    return base64.b64encode(password.encode()).decode()


class ContainerRegistrySyncTest(unittest.TestCase):
    def setUp(self):
        # Load a fresh module instance per test so the monkeypatches done by
        # one test (e.g. replacing sync_registry or systemExit) cannot leak
        # into another.
        satellite_tools_dir = os.path.dirname(
            inspect.getfile(spacewalk.satellite_tools)
        )
        self.mod = _load_source(
            "uyuni_container_registry_sync",
            os.path.join(satellite_tools_dir, "uyuni-container-registry-sync"),
        )
        self.mod.rhnSQL = Mock()

    def test_decode_password(self):
        # pylint: disable-next=protected-access
        self.assertEqual("secret", self.mod._decode_password(_encode("secret")))

    def test_resolve_credentials_explicit(self):
        self.mod.rhnSQL.prepare.return_value.fetchone_dict.return_value = {
            "username": "admin",
            "password": _encode("secret"),
        }
        # pylint: disable-next=protected-access
        creds = self.mod._resolve_credentials("registry.opensuse.org", 42)
        self.assertEqual(("admin", "secret"), creds)
        self.mod.rhnSQL.prepare.return_value.execute.assert_called_once_with(id=42)

    def test_resolve_credentials_scc_for_registry_suse_com(self):
        self.mod.rhnSQL.prepare.return_value.fetchone_dict.return_value = {
            "username": "scc-user",
            "password": _encode("scc-pass"),
        }
        # pylint: disable-next=protected-access
        creds = self.mod._resolve_credentials("registry.suse.com", None)
        self.assertEqual(("scc-user", "scc-pass"), creds)

    def test_resolve_credentials_none_for_other_registry(self):
        # pylint: disable-next=protected-access
        creds = self.mod._resolve_credentials("registry.opensuse.org", None)
        self.assertIsNone(creds)
        self.mod.rhnSQL.prepare.assert_not_called()

    def test_sync_image_success(self):
        image = {"repository": "suse/kea", "tag": "3.0", "arch": "amd64"}
        copy_result = Mock(returncode=0)
        inspect_result = Mock(
            returncode=0,
            stdout=json.dumps(
                {
                    "Digest": "sha256:abcd",
                    "LayersData": [{"Size": 1000}, {"Size": 2000}],
                }
            ),
        )
        # pylint: disable-next=protected-access
        self.mod._run = Mock(side_effect=[copy_result, inspect_result])

        # pylint: disable-next=protected-access
        success, digest, size_bytes, error = self.mod._sync_image(
            "registry.suse.com", ("user", "pass"), "localhost:5000", image
        )

        self.assertTrue(success)
        self.assertEqual("sha256:abcd", digest)
        self.assertEqual(3000, size_bytes)
        self.assertIsNone(error)

        # pylint: disable-next=protected-access
        copy_cmd = self.mod._run.call_args_list[0].args[0]
        self.assertIn("--override-os", copy_cmd)
        self.assertIn("linux", copy_cmd)
        self.assertIn("--override-arch", copy_cmd)
        self.assertIn("amd64", copy_cmd)
        self.assertIn("--src-creds=user:pass", copy_cmd)
        self.assertIn("--remove-signatures", copy_cmd)
        self.assertIn("docker://registry.suse.com/suse/kea:3.0", copy_cmd)
        self.assertIn("docker://localhost:5000/suse/kea:3.0-amd64", copy_cmd)

        # pylint: disable-next=protected-access
        inspect_cmd = self.mod._run.call_args_list[1].args[0]
        self.assertIn("--tls-verify=false", inspect_cmd)
        self.assertIn("docker://localhost:5000/suse/kea:3.0-amd64", inspect_cmd)

    def test_sync_image_dest_tag_is_arch_suffixed_to_avoid_overwrite(self):
        # Two image rows for the same (repository, tag) but different arch must
        # write to different destination tags, otherwise the second sync would
        # silently replace the first arch's image (skopeo --override-arch always
        # produces a single-arch image at the destination, never a merged list).
        amd64_image = {"repository": "suse/kea", "tag": "latest", "arch": "amd64"}
        arm64_image = {"repository": "suse/kea", "tag": "latest", "arch": "arm64"}
        # pylint: disable-next=protected-access
        self.mod._run = Mock(
            return_value=Mock(
                returncode=0,
                stdout=json.dumps({"Digest": "sha256:abcd", "LayersData": []}),
            )
        )

        # pylint: disable-next=protected-access
        self.mod._sync_image("registry.suse.com", None, "localhost:5000", amd64_image)
        # pylint: disable-next=protected-access
        self.mod._sync_image("registry.suse.com", None, "localhost:5000", arm64_image)

        # pylint: disable-next=protected-access
        amd64_copy_cmd = self.mod._run.call_args_list[0].args[0]
        # pylint: disable-next=protected-access
        arm64_copy_cmd = self.mod._run.call_args_list[2].args[0]
        self.assertIn("docker://localhost:5000/suse/kea:latest-amd64", amd64_copy_cmd)
        self.assertIn("docker://localhost:5000/suse/kea:latest-arm64", arm64_copy_cmd)

    def test_inspect_failure_is_reported(self):
        # pylint: disable-next=protected-access
        self.mod._run = Mock(return_value=Mock(returncode=1, stderr="boom"))

        # pylint: disable-next=protected-access
        digest, size_bytes = self.mod._inspect("localhost:5000/suse/kea:3.0")

        self.assertIsNone(digest)
        self.assertIsNone(size_bytes)

    def test_sync_image_no_credentials(self):
        image = {"repository": "suse/kea", "tag": "3.0", "arch": "amd64"}
        # pylint: disable-next=protected-access
        self.mod._run = Mock(
            return_value=Mock(
                returncode=0,
                stdout=json.dumps({"Digest": "sha256:abcd", "LayersData": []}),
            )
        )

        # pylint: disable-next=protected-access
        self.mod._sync_image("registry.opensuse.org", None, "localhost:5000", image)

        # pylint: disable-next=protected-access
        copy_cmd = self.mod._run.call_args_list[0].args[0]
        self.assertFalse(any(arg.startswith("--src-creds") for arg in copy_cmd))

    def test_sync_image_failure(self):
        image = {"repository": "suse/kea", "tag": "3.0", "arch": "amd64"}
        # pylint: disable-next=protected-access
        self.mod._run = Mock(return_value=Mock(returncode=1, stderr="not found"))

        # pylint: disable-next=protected-access
        success, digest, size_bytes, error = self.mod._sync_image(
            "registry.suse.com", None, "localhost:5000", image
        )

        self.assertFalse(success)
        self.assertIsNone(digest)
        self.assertIsNone(size_bytes)
        self.assertEqual("not found", error)
        # skopeo inspect must not run after a failed copy
        # pylint: disable-next=protected-access
        self.assertEqual(1, self.mod._run.call_count)

    def test_bind_many(self):
        # pylint: disable-next=protected-access
        params, placeholders = self.mod._bind_many([10, 20, 30])

        self.assertEqual({"p_0": 10, "p_1": 20, "p_2": 30}, params)
        self.assertEqual([":p_0", ":p_1", ":p_2"], placeholders)

    def test_sync_registry_no_such_registry(self):
        self.mod.rhnSQL.prepare.return_value.fetchone_dict.return_value = None
        self.mod.systemExit = Mock(side_effect=SystemExit)

        self.assertRaises(SystemExit, self.mod.sync_registry, 999, "localhost:5000")
        self.mod.systemExit.assert_called_once_with(
            1, "No such container registry: 999"
        )

    def test_sync_registry_counts_failures(self):
        registry_cursor = MagicMock()
        registry_cursor.fetchone_dict.return_value = {
            "uri": "registry.opensuse.org",
            "creds_id": None,
        }
        images_cursor = MagicMock()
        images_cursor.fetchall_dict.return_value = [
            {"id": 1, "repository": "suse/kea", "tag": "3.0", "arch": "amd64"},
            {"id": 2, "repository": "suse/kea", "tag": "3.0", "arch": "arm64"},
        ]
        update_cursor = MagicMock()
        self.mod.rhnSQL.prepare.side_effect = [
            registry_cursor,
            images_cursor,
            update_cursor,
            update_cursor,
        ]
        # pylint: disable-next=protected-access
        self.mod._sync_image = Mock(
            side_effect=[
                (True, "sha256:aaa", 3000, None),
                (False, None, None, "boom"),
            ]
        )

        failures = self.mod.sync_registry(1, "localhost:5000")

        self.assertEqual(1, failures)
        self.assertEqual(2, update_cursor.execute.call_count)
        update_cursor.execute.assert_any_call(
            id=1,
            status="success",
            digest="sha256:aaa",
            size_bytes=3000,
            error_message=None,
        )
        update_cursor.execute.assert_any_call(
            id=2, status="failed", digest=None, size_bytes=None, error_message="boom"
        )
        self.assertEqual(2, self.mod.rhnSQL.commit.call_count)

    def test_update_image_status_keeps_digest_and_size_on_failure(self):
        # A failed sync must not erase the digest/size recorded by a previous
        # successful sync: the SQL uses COALESCE so a NULL bind leaves the
        # existing column value in place.
        # pylint: disable-next=protected-access
        statement = self.mod._UPDATE_IMAGE_STATUS.statement
        self.assertIn("digest = COALESCE(:digest, digest)", statement)
        self.assertIn("size_bytes = COALESCE(:size_bytes, size_bytes)", statement)

    def test_sync_registry_filters_by_image_ids(self):
        registry_cursor = MagicMock()
        registry_cursor.fetchone_dict.return_value = {
            "uri": "registry.opensuse.org",
            "creds_id": None,
        }
        images_cursor = MagicMock()
        images_cursor.fetchall_dict.return_value = [
            {"id": 2, "repository": "suse/kea", "tag": "3.0", "arch": "arm64"},
        ]
        update_cursor = MagicMock()
        self.mod.rhnSQL.prepare.side_effect = [
            registry_cursor,
            images_cursor,
            update_cursor,
        ]
        # pylint: disable-next=protected-access
        self.mod._sync_image = Mock(return_value=(True, "sha256:aaa", 3000, None))

        failures = self.mod.sync_registry(1, "localhost:5000", [2])

        self.assertEqual(0, failures)
        # the images query was built from the by-ids template with one placeholder
        images_query = self.mod.rhnSQL.prepare.call_args_list[1].args[0]
        self.assertIn("id IN (:p_0)", images_query)
        images_cursor.execute.assert_called_once_with(registry_id=1, p_0=2)

    def test_main_requires_registry_id(self):
        self.mod.systemExit = Mock(side_effect=SystemExit)
        with patch("sys.argv", ["uyuni-container-registry-sync"]):
            self.assertRaises(SystemExit, self.mod.main)
        self.mod.systemExit.assert_called_once_with(1, "--registry-id is required.")

    def test_main_initializes_and_closes_db(self):
        self.mod.sync_registry = Mock(return_value=0)
        with patch("sys.argv", ["uyuni-container-registry-sync", "--registry-id", "7"]):
            ret = self.mod.main()

        self.assertEqual(0, ret)
        self.mod.rhnSQL.initDB.assert_called_once()
        self.mod.rhnSQL.closeDB.assert_called_once()
        self.mod.sync_registry.assert_called_once_with(
            7, self.mod.DEFAULT_LOCAL_REGISTRY, None
        )

    def test_main_passes_repeatable_image_ids(self):
        self.mod.sync_registry = Mock(return_value=0)
        with patch(
            "sys.argv",
            [
                "uyuni-container-registry-sync",
                "--registry-id",
                "7",
                "--image-id",
                "2",
                "--image-id",
                "5",
            ],
        ):
            self.mod.main()

        self.mod.sync_registry.assert_called_once_with(
            7, self.mod.DEFAULT_LOCAL_REGISTRY, [2, 5]
        )

    def test_main_returns_1_on_failures(self):
        self.mod.sync_registry = Mock(return_value=2)
        with patch("sys.argv", ["uyuni-container-registry-sync", "--registry-id", "7"]):
            ret = self.mod.main()

        self.assertEqual(1, ret)


if __name__ == "__main__":
    unittest.main()
