#!/usr/bin/env python
# pylint: disable=missing-module-docstring,missing-function-docstring
# pylint: disable=protected-access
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


def _copy_ok():
    return Mock(returncode=0, stdout="", stderr="")


def _inspect_ok(digest="sha256:abcd", layers=None):
    layers = [{"Size": 1000}] if layers is None else layers
    return Mock(
        returncode=0,
        stdout=json.dumps({"Digest": digest, "LayersData": layers}),
        stderr="",
    )


def _list_tags_ok(tags):
    return Mock(returncode=0, stdout=json.dumps({"Tags": tags}), stderr="")


def _tracked_image(**overrides):
    image = {
        "id": 1,
        "repository": "suse/kea",
        "tag": "5.2.2",
        "arch": "amd64",
        "track_latest": True,
        "tag_pattern": r"^5\.2\.\d+(-\d+)?$",
        "keep_previous_count": None,
    }
    image.update(overrides)
    return image


class ContainerRegistrySyncTestBase(unittest.TestCase):
    """Load a fresh copy of the sync script for each test."""

    def setUp(self):
        # Load a fresh module instance per test so the monkeypatches done by
        # one test (e.g. replacing _run or systemExit) cannot leak into
        # another.
        satellite_tools_dir = os.path.dirname(
            inspect.getfile(spacewalk.satellite_tools)
        )
        self.mod = _load_source(
            "uyuni_container_registry_sync",
            os.path.join(satellite_tools_dir, "uyuni-container-registry-sync"),
        )
        self.mod.rhnSQL = Mock()


class TagPatternTest(ContainerRegistrySyncTestBase):
    def test_derive_pattern_from_patch_tag(self):
        # The series is everything up to the last dotted component, so 5.2.x
        # never jumps to 5.3.x.
        # pylint: disable-next=protected-access
        self.assertEqual(r"^5\.2\.\d+(-\d+)?$", self.mod.derive_tag_pattern("5.2.2"))

    def test_derive_pattern_ignores_build_suffix(self):
        # pylint: disable-next=protected-access
        pattern = self.mod.derive_tag_pattern("5.2.2-1")
        self.assertEqual(r"^5\.2\.\d+(-\d+)?$", pattern)
        # pylint: disable-next=protected-access
        self.assertTrue(self.mod._matches(pattern, "5.2.3-2"))

    def test_derive_pattern_from_minor_tag(self):
        # A two component start tag tracks its minor version.
        # pylint: disable-next=protected-access
        pattern = self.mod.derive_tag_pattern("3.0")
        self.assertEqual(r"^3\.\d+(-\d+)?$", pattern)

    def test_derive_pattern_with_build_prefix(self):
        # pylint: disable-next=protected-access
        pattern = self.mod.derive_tag_pattern("3.0-30.15")
        self.assertEqual(r"^3\.0\-30\.\d+(-\d+)?$", pattern)
        # pylint: disable-next=protected-access
        self.assertTrue(self.mod._matches(pattern, "3.0-30.17"))

    def test_derive_pattern_none_for_unversioned_tag(self):
        # "latest" has no series to follow: such rows are pinned.
        # pylint: disable-next=protected-access
        self.assertIsNone(self.mod.derive_tag_pattern("latest"))

    def test_matches_rejects_other_series(self):
        # pylint: disable-next=protected-access
        pattern = self.mod.derive_tag_pattern("5.2.2")
        # pylint: disable-next=protected-access
        self.assertFalse(self.mod._matches(pattern, "5.3.0"))
        # pylint: disable-next=protected-access
        self.assertFalse(self.mod._matches(pattern, "5.2.2-latest"))

    def test_matches_tolerates_invalid_pattern(self):
        # pylint: disable-next=protected-access
        self.assertFalse(self.mod._matches("^(", "5.2.2"))

    def test_compare_tags_uses_rpm_ordering(self):
        # pylint: disable-next=protected-access
        self.assertLess(self.mod._compare_tags("5.1.3", "5.1.3-1"), 0)
        # pylint: disable-next=protected-access
        self.assertLess(self.mod._compare_tags("5.1.3-2", "5.1.4"), 0)
        # pylint: disable-next=protected-access
        self.assertLess(self.mod._compare_tags("5.2.2", "5.2.10"), 0)


class TrackedRangeTest(ContainerRegistrySyncTestBase):
    def _range(self, upstream, start, keep, from_tag=None):
        image = _tracked_image(tag=start)
        # pylint: disable-next=protected-access
        image["tag_pattern"] = self.mod.derive_tag_pattern(start)
        # pylint: disable-next=protected-access
        return self.mod._tracked_range(image, upstream, keep, from_tag)

    def test_keeps_current_plus_previous(self):
        self.assertEqual(
            ["5.2.3", "5.2.4"],
            self._range(["5.2.2", "5.2.3", "5.2.4"], "5.2.2", 1),
        )

    def test_keep_two_gives_three_tags(self):
        self.assertEqual(
            ["5.2.2", "5.2.3", "5.2.4"],
            self._range(["5.2.2", "5.2.3", "5.2.4"], "5.2.2", 2),
        )

    def test_count_wins_over_start_tag(self):
        # The start tag only floors the window; it does not force inclusion.
        self.assertEqual(
            ["5.2.7", "5.2.8", "5.2.9"],
            self._range(["5.2.2", "5.2.7", "5.2.8", "5.2.9"], "5.2.2", 2),
        )

    def test_build_suffix_ordering(self):
        self.assertEqual(
            ["5.1.3-2", "5.1.4"],
            self._range(["5.1.3", "5.1.3-1", "5.1.3-2", "5.1.4"], "5.1.3-2", 1),
        )

    def test_other_series_is_never_selected(self):
        # A 3.0 row follows its own minor versions but never a 5.2 series.
        self.assertEqual(
            ["3.0", "3.1"],
            self._range(["3.0", "3.1", "5.2.1", "5.2.2"], "3.0", 1),
        )

    def test_from_tag_overrides_floor(self):
        self.assertEqual(
            ["5.2.3", "5.2.4"],
            self._range(["5.2.2", "5.2.3", "5.2.4"], "5.2.4", 1, from_tag="5.2.3"),
        )

    def test_no_match_returns_empty(self):
        self.assertEqual([], self._range(["6.0.1"], "5.2.2", 1))


class CredentialsTest(ContainerRegistrySyncTestBase):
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
        self.assertEqual([("admin", "secret")], creds)
        self.mod.rhnSQL.prepare.return_value.execute.assert_called_once_with(id=42)

    def test_resolve_credentials_lists_every_scc_credential(self):
        # SCC credentials are global, so every one is a candidate: which one
        # works depends on the subscriptions the customer owns.
        self.mod.rhnSQL.prepare.return_value.fetchall_dict.return_value = [
            {"username": "primary", "password": _encode("p1")},
            {"username": "other", "password": _encode("p2")},
        ]
        # pylint: disable-next=protected-access
        creds = self.mod._resolve_credentials("registry.suse.com", None)
        self.assertEqual([("primary", "p1"), ("other", "p2")], creds)

    def test_resolve_credentials_anonymous_for_public_registry(self):
        # pylint: disable-next=protected-access
        creds = self.mod._resolve_credentials("registry.opensuse.org", None)
        self.assertEqual([None], creds)
        self.mod.rhnSQL.prepare.assert_not_called()

    def test_auth_failure_detection(self):
        # pylint: disable-next=protected-access
        self.assertTrue(
            self.mod._is_auth_failure("unauthorized: authentication required")
        )
        # pylint: disable-next=protected-access
        self.assertTrue(self.mod._is_auth_failure("denied: requested access is denied"))
        # pylint: disable-next=protected-access
        self.assertFalse(self.mod._is_auth_failure("manifest unknown"))

    def test_with_credentials_forces_no_creds_when_anonymous(self):
        # pylint: disable-next=protected-access
        cmd = self.mod._with_credentials(["skopeo"], None, "--creds")
        self.assertIn("--no-creds", cmd)
        # pylint: disable-next=protected-access
        cmd = self.mod._with_credentials(["skopeo"], ("u", "p"), "--creds")
        self.assertIn("--creds=u:p", cmd)
        self.assertNotIn("--no-creds", cmd)


class SyncImageTest(ContainerRegistrySyncTestBase):
    def test_pinned_image_is_copied_when_the_digest_changed(self):
        image = _tracked_image(tag="latest", track_latest=False, tag_pattern=None)
        self.mod._run = Mock(
            side_effect=[
                # upstream digest differs from the local one, so a copy happens
                _inspect_ok("sha256:new"),
                _inspect_ok("sha256:old"),
                _copy_ok(),
                _inspect_ok("sha256:pin"),
            ]
        )

        result = self.mod._sync_image(
            "registry.suse.com", None, "localhost:5000", image, 1
        )

        success, tag, digest, _, window, error = result[:6]
        self.assertTrue(success)
        self.assertEqual("latest", tag)
        self.assertEqual("sha256:pin", digest)
        self.assertEqual([("latest", "sha256:pin", 1000)], window)
        self.assertIsNone(error)

    def test_pinned_image_skips_the_copy_when_the_digest_matches(self):
        # A copy still walks every blob even when nothing changed, so an
        # unchanged digest is detected with two inspects and no copy.
        image = _tracked_image(tag="latest", track_latest=False, tag_pattern=None)
        self.mod._run = Mock(
            side_effect=[_inspect_ok("sha256:same"), _inspect_ok("sha256:same")]
        )

        result = self.mod._sync_image(
            "registry.suse.com", None, "localhost:5000", image, 1
        )

        self.assertTrue(result[0])
        self.assertEqual("sha256:same", result[2])
        self.assertEqual(2, self.mod._run.call_count)

    def test_tracked_image_advances_to_newest_in_series(self):
        image = _tracked_image()
        self.mod._run = Mock(
            side_effect=[
                _list_tags_ok(["5.2.2", "5.2.3", "5.2.4"]),
                # 5.2.3: inspect upstream, inspect local (absent), copy, inspect
                _inspect_ok("sha256:t3"),
                Mock(returncode=1, stdout="", stderr="not found"),
                _copy_ok(),
                _inspect_ok("sha256:t3"),
                # 5.2.4: same sequence
                _inspect_ok("sha256:t4"),
                Mock(returncode=1, stdout="", stderr="not found"),
                _copy_ok(),
                _inspect_ok("sha256:t4"),
                # pruning: list local tags, inspect kept tags
                _list_tags_ok(["5.2.3-amd64", "5.2.4-amd64"]),
                _inspect_ok("sha256:t3"),
                _inspect_ok("sha256:t4"),
            ]
        )

        result = self.mod._sync_image(
            "registry.suse.com", None, "localhost:5000", image, 1
        )

        success, tag, digest, _, window, error = result[:6]
        self.assertTrue(success)
        self.assertEqual("5.2.4", tag)
        self.assertEqual("sha256:t4", digest)
        self.assertEqual(
            [("5.2.3", "sha256:t3", 1000), ("5.2.4", "sha256:t4", 1000)], window
        )
        self.assertIsNone(error)

    def test_tracked_image_fails_when_no_tag_matches(self):
        image = _tracked_image()
        # pylint: disable-next=protected-access
        self.mod._run = Mock(side_effect=[_list_tags_ok(["6.0.1"])])

        # pylint: disable-next=protected-access
        result = self.mod._sync_image(
            "registry.suse.com", None, "localhost:5000", image, 1
        )

        success, tag, _, _, window, error = result[:6]
        self.assertFalse(success)
        self.assertEqual("5.2.2", tag)
        self.assertEqual([], window)
        self.assertIn("matches", error)

    def test_tracked_image_fails_when_upstream_is_unreadable(self):
        image = _tracked_image()
        # pylint: disable-next=protected-access
        self.mod._run = Mock(return_value=Mock(returncode=1, stderr="boom"))

        # pylint: disable-next=protected-access
        result = self.mod._sync_image(
            "registry.suse.com", None, "localhost:5000", image, 1
        )

        success, _, _, _, _, error = result[:6]
        self.assertFalse(success)
        self.assertIn("Could not list tags", error)

    def test_copy_failure_does_not_delete_anything(self):
        image = _tracked_image(tag="5.2.3")
        self.mod._run = Mock(
            side_effect=[
                _list_tags_ok(["5.2.3", "5.2.4"]),
                # 5.2.4: no local copy yet, so the upstream inspect is enough
                _inspect_ok("sha256:t3"),
                Mock(returncode=1, stdout="", stderr="not found"),
                Mock(returncode=1, stdout="", stderr="denied"),
            ]
        )

        result = self.mod._sync_image(
            "registry.suse.com", None, "localhost:5000", image, 1
        )

        self.assertFalse(result[0])
        self.assertEqual("denied", result[5])
        # list-tags, two inspects and the failed copy: no delete ever ran
        self.assertEqual(4, self.mod._run.call_count)

    def test_destination_tag_is_arch_suffixed(self):
        image = _tracked_image(track_latest=False, tag="latest", tag_pattern=None)
        self.mod._run = Mock(
            side_effect=[
                _inspect_ok("sha256:new"),
                _inspect_ok("sha256:old"),
                _copy_ok(),
                _inspect_ok(),
            ]
        )

        self.mod._sync_image("registry.suse.com", None, "localhost:5000", image, 1)

        copy_call = next(
            call
            for call in self.mod._run.call_args_list
            if len(call.args[0]) > 1 and call.args[0][1] == "copy"
        )
        copy_cmd = copy_call.args[0]
        self.assertIn("docker://localhost:5000/suse/kea:latest-amd64", copy_cmd)
        self.assertIn("--override-arch", copy_cmd)
        self.assertIn("--remove-signatures", copy_cmd)
        self.assertIn("--src-tls-verify=false", copy_cmd)


class PruneTest(ContainerRegistrySyncTestBase):
    def test_prune_deletes_only_other_arch_suffixed_tags(self):
        # pylint: disable-next=protected-access
        self.mod._run = Mock(
            side_effect=[
                _list_tags_ok(["5.2.2-amd64", "5.2.3-amd64", "3.0-arm64", "latest"]),
                _inspect_ok("sha256:keep"),
                _inspect_ok("sha256:old"),
                Mock(returncode=0, stdout="", stderr=""),
            ]
        )

        # pylint: disable-next=protected-access
        pruned = self.mod._prune("localhost:5000", "suse/kea", "amd64", kept=["5.2.3"])

        self.assertEqual(["5.2.2"], pruned)
        # pylint: disable-next=protected-access
        delete_cmd = self.mod._run.call_args_list[-1].args[0]
        self.assertIn("docker://localhost:5000/suse/kea:5.2.2-amd64", delete_cmd)

    def test_prune_skips_tags_sharing_a_digest_with_a_kept_tag(self):
        # Registries delete by manifest digest, so deleting an alias would break
        # the tag we are keeping.
        # pylint: disable-next=protected-access
        self.mod._run = Mock(
            side_effect=[
                _list_tags_ok(["5.2.3-amd64", "5.2.4-amd64"]),
                _inspect_ok("sha256:shared"),
                _inspect_ok("sha256:shared"),
            ]
        )

        # pylint: disable-next=protected-access
        pruned = self.mod._prune("localhost:5000", "suse/kea", "amd64", kept=["5.2.4"])

        self.assertEqual([], pruned)


class SyncRegistryTest(ContainerRegistrySyncTestBase):
    def _cursors(self, images, uri="registry.opensuse.org", creds_id=None):
        registry_cursor = MagicMock()
        registry_cursor.fetchone_dict.return_value = {"uri": uri, "creds_id": creds_id}
        images_cursor = MagicMock()
        images_cursor.fetchall_dict.return_value = images
        return [registry_cursor, images_cursor]

    def test_no_such_registry(self):
        self.mod.rhnSQL.prepare.return_value.fetchone_dict.return_value = None
        self.mod.systemExit = Mock(side_effect=SystemExit)

        self.assertRaises(SystemExit, self.mod.sync_registry, 999, "localhost:5000")
        self.mod.systemExit.assert_called_once_with(
            1, "No such container registry: 999"
        )

    def test_counts_failures_and_persists_success(self):
        preparers = self._cursors([_tracked_image(), _tracked_image(id=2)])
        update_ok = MagicMock()
        delete_tags = MagicMock()
        insert_tag = MagicMock()
        update_failed = MagicMock()
        self.mod.rhnSQL.prepare.side_effect = preparers + [
            update_ok,
            delete_tags,
            insert_tag,
            update_failed,
        ]
        self.mod._sync_image = Mock(
            side_effect=[
                (
                    True,
                    "5.2.4",
                    "sha256:aaa",
                    3000,
                    [("5.2.4", "sha256:aaa", 3000)],
                    None,
                ),
                (False, "5.2.2", None, None, [], "boom"),
            ]
        )

        failures = self.mod.sync_registry(1, "localhost:5000")

        self.assertEqual(1, failures)
        update_ok.execute.assert_called_once_with(
            id=1, tag="5.2.4", digest="sha256:aaa", size_bytes=3000
        )
        delete_tags.execute.assert_called_once_with(image_id=1)
        insert_tag.execute.assert_called_once_with(
            image_id=1, tag="5.2.4", digest="sha256:aaa", size_bytes=3000
        )
        update_failed.execute.assert_called_once_with(id=2, error_message="boom")

    def test_retries_with_the_next_credential_on_auth_failure(self):
        preparers = self._cursors(
            [_tracked_image()], uri="registry.suse.com", creds_id=None
        )
        update_ok = MagicMock()
        delete_tags = MagicMock()
        insert_tag = MagicMock()
        self.mod.rhnSQL.prepare.side_effect = preparers + [
            update_ok,
            delete_tags,
            insert_tag,
        ]
        self.mod._resolve_credentials = Mock(
            return_value=[("first", "p1"), ("second", "p2")]
        )
        self.mod._sync_image = Mock(
            side_effect=[
                (
                    False,
                    "5.2.2",
                    None,
                    None,
                    [],
                    "unauthorized: authentication required",
                ),
                (True, "5.2.4", "sha256:ok", 10, [("5.2.4", "sha256:ok", 10)], None),
            ]
        )

        failures = self.mod.sync_registry(1, "localhost:5000")

        self.assertEqual(0, failures)
        self.assertEqual(2, self.mod._sync_image.call_count)
        self.assertEqual(
            ("second", "p2"), self.mod._sync_image.call_args_list[1].args[1]
        )

    def test_reports_failure_when_no_credential_works(self):
        preparers = self._cursors(
            [_tracked_image()], uri="registry.suse.com", creds_id=None
        )
        update_failed = MagicMock()
        self.mod.rhnSQL.prepare.side_effect = preparers + [update_failed]
        self.mod._resolve_credentials = Mock(return_value=[("only", "p1")])
        self.mod._sync_image = Mock(
            return_value=(False, "5.2.2", None, None, [], "denied: access denied")
        )

        failures = self.mod.sync_registry(1, "localhost:5000")

        self.assertEqual(1, failures)
        self.assertEqual(
            "No configured credentials grant access to this image",
            update_failed.execute.call_args.kwargs["error_message"],
        )

    def test_filters_by_image_ids(self):
        preparers = self._cursors([_tracked_image(id=2)])
        update_ok = MagicMock()
        delete_tags = MagicMock()
        insert_tag = MagicMock()
        self.mod.rhnSQL.prepare.side_effect = preparers + [
            update_ok,
            delete_tags,
            insert_tag,
        ]
        self.mod._sync_image = Mock(
            return_value=(
                True,
                "5.2.4",
                "sha256:a",
                1,
                [("5.2.4", "sha256:a", 1)],
                None,
            )
        )

        failures = self.mod.sync_registry(1, "localhost:5000", [2])

        self.assertEqual(0, failures)
        images_query = self.mod.rhnSQL.prepare.call_args_list[1].args[0]
        self.assertIn("id IN (:p_0)", images_query)


class CommandLineTest(ContainerRegistrySyncTestBase):
    def test_requires_registry_id(self):
        self.mod.systemExit = Mock(side_effect=SystemExit)
        with patch("sys.argv", ["uyuni-container-registry-sync"]):
            self.assertRaises(SystemExit, self.mod.main)
        self.mod.systemExit.assert_called_once_with(1, "--registry-id is required.")

    def test_rejects_negative_keep_previous_count(self):
        self.mod.systemExit = Mock(side_effect=SystemExit)
        with patch(
            "sys.argv",
            [
                "uyuni-container-registry-sync",
                "--registry-id",
                "7",
                "--keep-previous-count",
                "-1",
            ],
        ):
            self.assertRaises(SystemExit, self.mod.main)

    def test_initializes_and_closes_db(self):
        self.mod.sync_registry = Mock(return_value=0)
        with patch("sys.argv", ["uyuni-container-registry-sync", "--registry-id", "7"]):
            ret = self.mod.main()

        self.assertEqual(0, ret)
        self.mod.rhnSQL.initDB.assert_called_once()
        self.mod.rhnSQL.closeDB.assert_called_once()
        self.mod.sync_registry.assert_called_once_with(
            7, self.mod.DEFAULT_LOCAL_REGISTRY, None, 1, None
        )

    def test_passes_repeatable_image_ids(self):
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
            7, self.mod.DEFAULT_LOCAL_REGISTRY, [2, 5], 1, None
        )

    def test_passes_keep_previous_and_from_tag(self):
        self.mod.sync_registry = Mock(return_value=0)
        with patch(
            "sys.argv",
            [
                "uyuni-container-registry-sync",
                "--registry-id",
                "7",
                "--keep-previous-count",
                "2",
                "--from-tag",
                "5.2.2",
            ],
        ):
            self.mod.main()

        self.mod.sync_registry.assert_called_once_with(
            7, self.mod.DEFAULT_LOCAL_REGISTRY, None, 2, "5.2.2"
        )

    def test_returns_1_on_failures(self):
        self.mod.sync_registry = Mock(return_value=2)
        with patch("sys.argv", ["uyuni-container-registry-sync", "--registry-id", "7"]):
            ret = self.mod.main()

        self.assertEqual(1, ret)


if __name__ == "__main__":
    unittest.main()
