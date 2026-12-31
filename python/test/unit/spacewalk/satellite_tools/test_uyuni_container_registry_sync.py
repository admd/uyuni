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
import hashlib
import io
import importlib
import importlib.machinery
import importlib.util
import inspect
import json
import os
import unittest
import urllib.error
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


def _list_tags_ok(tags):
    return Mock(returncode=0, stdout=json.dumps({"Tags": tags}), stderr="")


_SERIES_5 = r"^5\.\d+\.\d+(-\d+)?$"
_SERIES_52 = r"^5\.2\.\d+(-\d+)?$"


def _tracked_image(**overrides):
    image = {
        "id": 1,
        "repository": "suse/kea",
        "tag": "5.2.2",
        "arches": ["amd64"],
        "track_latest": True,
        "tag_pattern": _SERIES_52,
        "keep_previous_count": None,
    }
    image.update(overrides)
    return image


def _pinned_image(**overrides):
    return _tracked_image(
        track_latest=False, tag="latest", tag_pattern=None, **overrides
    )


class ContainerRegistrySyncTestBase(unittest.TestCase):
    """Load a fresh copy of the sync script for each test."""

    def setUp(self):
        # A fresh module per test keeps monkeypatches from leaking.
        satellite_tools_dir = os.path.dirname(
            inspect.getfile(spacewalk.satellite_tools)
        )
        self.mod = _load_source(
            "uyuni_container_registry_sync",
            os.path.join(satellite_tools_dir, "uyuni-container-registry-sync"),
        )
        self.mod.rhnSQL = Mock()

    def stderr_of(self, stderr):
        return " ".join(call.args[0] for call in stderr.write.call_args_list)


class TagPatternTest(ContainerRegistrySyncTestBase):
    def test_matches_rejects_other_series(self):
        self.assertTrue(self.mod._matches(_SERIES_52, "5.2.3-2"))
        self.assertFalse(self.mod._matches(_SERIES_52, "5.3.0"))
        self.assertFalse(self.mod._matches(_SERIES_52, "5.2.2-latest"))

    def test_matches_tolerates_invalid_pattern(self):
        self.assertFalse(self.mod._matches("^(", "5.2.2"))

    def test_compare_tags_uses_rpm_ordering(self):
        self.assertLess(self.mod._compare_tags("5.2.2", "5.2.10"), 0)


class TrackedRangeTest(ContainerRegistrySyncTestBase):
    def _range(self, upstream, start, keep, mirrored=None, pattern=_SERIES_5):
        image = _tracked_image(tag=start, tag_pattern=pattern)
        return self.mod._tracked_range(image, upstream, keep, mirrored)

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

    def test_start_tag_floors_the_first_sync(self):
        self.assertEqual(
            ["5.2.3"], self._range(["5.2.1", "5.2.2", "5.2.3"], "5.2.3", 1)
        )

    def test_build_suffix_ordering(self):
        self.assertEqual(
            ["5.1.3-2", "5.1.4"],
            self._range(["5.1.3", "5.1.3-1", "5.1.3-2", "5.1.4"], "5.1.3-2", 1),
        )

    def test_other_series_is_never_selected(self):
        self.assertEqual(
            ["3.0", "3.1"],
            self._range(
                ["3.0", "3.1", "5.2.1", "5.2.2"],
                "3.0",
                1,
                pattern=r"^3\.\d+(-\d+)?$",
            ),
        )

    def test_no_match_returns_empty(self):
        self.assertEqual([], self._range(["6.0.1"], "5.2.2", 1))

    def test_window_stays_anchored_on_the_oldest_mirrored_tag(self):
        # The row's tag advances every sync; flooring on it alone would drop
        # one kept tag per run.
        upstream = ["5.1.4", "5.1.5", "5.1.6"]
        self.assertEqual(
            ["5.1.5", "5.1.6"],
            self._range(upstream, "5.1.6", 1, ["5.1.5", "5.1.6"]),
        )

    def test_mirrored_tags_floor_the_window(self):
        self.assertEqual(
            ["5.1.5", "5.1.6"],
            self._range(["5.1.4", "5.1.5", "5.1.6"], "5.1.6", 2, ["5.1.5", "5.1.6"]),
        )

    def test_window_keeps_the_requested_count_as_the_series_grows(self):
        upstream = ["5.1.4", "5.1.5", "5.1.6", "5.1.7"]
        self.assertEqual(
            ["5.1.6", "5.1.7"],
            self._range(upstream, "5.1.7", 1, ["5.1.5", "5.1.6"]),
        )


class CredentialsTest(ContainerRegistrySyncTestBase):
    def test_resolve_credentials_explicit(self):
        self.mod.rhnSQL.prepare.return_value.fetchone_dict.return_value = {
            "username": "admin",
            "password": _encode("secret"),
        }
        creds = self.mod._resolve_credentials("registry.opensuse.org", 42)
        self.assertEqual([("admin", "secret")], creds)
        self.mod.rhnSQL.prepare.return_value.execute.assert_called_once_with(id=42)

    def test_resolve_credentials_lists_every_scc_credential(self):
        self.mod.rhnSQL.prepare.return_value.fetchall_dict.return_value = [
            {"username": "primary", "password": _encode("p1")},
            {"username": "other", "password": _encode("p2")},
        ]
        creds = self.mod._resolve_credentials("registry.suse.com", None)
        self.assertEqual([("primary", "p1"), ("other", "p2")], creds)

    def test_resolve_credentials_anonymous_for_public_registry(self):
        creds = self.mod._resolve_credentials("registry.opensuse.org", None)
        self.assertEqual([None], creds)
        self.mod.rhnSQL.prepare.assert_not_called()

    def test_resolve_credentials_fails_when_the_named_row_is_gone(self):
        self.mod.rhnSQL.prepare.return_value.fetchone_dict.return_value = None
        with self.assertRaises(LookupError):
            self.mod._resolve_credentials("registry.suse.com", 42)

    def test_auth_failure_detection(self):
        for message in (
            "unauthorized: authentication required",
            "denied: requested access to the resource is denied",
            "denied: access forbidden",
            "reading manifest: status 401",
            "reading manifest: status 403",
        ):
            with self.subTest(message=message):
                self.assertTrue(self.mod._is_auth_failure(message))

    def test_auth_failure_ignores_other_failures(self):
        # No other credential can fix these, so they must not trigger the fallback.
        for message in (
            "manifest unknown",
            "permission denied opening /tmp/x",
            "x509: certificate denied by policy",
        ):
            with self.subTest(message=message):
                self.assertFalse(self.mod._is_auth_failure(message))

    def test_run_reports_a_timeout_in_the_requested_mode(self):
        self.mod.subprocess.run = Mock(
            side_effect=self.mod.subprocess.TimeoutExpired(cmd="skopeo", timeout=1)
        )
        result = self.mod._run(["skopeo", "copy"], timeout=1)
        self.assertEqual(124, result.returncode)
        self.assertIn("timed out", result.stderr)

        result = self.mod._run(["skopeo", "inspect"], encoding=None, timeout=1)
        self.assertIsInstance(result.stdout, bytes)
        self.assertIsInstance(result.stderr, bytes)

    def test_inspect_raw_reports_a_timeout_instead_of_crashing(self):
        self.mod.subprocess.run = Mock(
            side_effect=self.mod.subprocess.TimeoutExpired(cmd="skopeo", timeout=1)
        )
        raw, digest, size, error = self.mod._inspect_raw("up/suse/kea:5.2.2")
        self.assertEqual((None, None, None), (raw, digest, size))
        self.assertIn("timed out", error)

    def test_metadata_calls_use_the_short_timeout(self):
        self.mod._run = Mock(return_value=_list_tags_ok([]))
        self.mod._list_upstream_tags("up", "suse/kea")
        self.mod._list_local_tags("local:5000", "suse/kea")
        for call in self.mod._run.call_args_list:
            self.assertEqual(self.mod.METADATA_COMMAND_TIMEOUT, call.kwargs["timeout"])

    def test_a_corrupt_stored_password_is_reported_not_crashed(self):
        with self.assertRaises(LookupError):
            self.mod._decode_password("!!!not-base64!!!")

    def test_a_missing_stored_password_is_reported_not_crashed(self):
        with self.assertRaises(LookupError):
            self.mod._decode_password(None)

    def test_an_unusable_scc_credential_does_not_hide_the_usable_ones(self):
        self.mod.rhnSQL.prepare.return_value.fetchall_dict.return_value = [
            {"username": "good", "password": _encode("secret")},
            {"username": "bad", "password": "!!!nope!!!"},
        ]
        self.assertEqual([("good", "secret")], self.mod._lookup_scc_credentials())

    def test_no_scc_credential_at_all_is_reported_clearly(self):
        self.mod.rhnSQL.prepare.return_value.fetchall_dict.return_value = []
        with self.assertRaises(LookupError) as raised:
            self.mod._lookup_scc_credentials()
        self.assertIn("No usable SCC credential", str(raised.exception))

    def test_every_scc_credential_unusable_is_reported_clearly(self):
        self.mod.rhnSQL.prepare.return_value.fetchall_dict.return_value = [
            {"username": "one", "password": None},
            {"username": "two", "password": "!!!nope!!!"},
        ]
        with self.assertRaises(LookupError) as raised:
            self.mod._lookup_scc_credentials()
        self.assertIn(
            "every stored password is missing or unreadable", str(raised.exception)
        )

    def test_a_local_tag_listing_failure_is_reported(self):
        self.mod._run = Mock(
            return_value=Mock(returncode=1, stdout="", stderr="timed out")
        )
        with patch("sys.stderr") as stderr:
            self.assertEqual([], self.mod._list_local_tags("local:5000", "suse/kea"))
        self.assertIn("timed out", self.stderr_of(stderr))

    def test_an_unknown_local_repository_is_silently_empty(self):
        self.mod._run = Mock(
            return_value=Mock(returncode=1, stdout="", stderr="Name unknown: x")
        )
        with patch("sys.stderr") as stderr:
            self.assertEqual([], self.mod._list_local_tags("local:5000", "suse/kea"))
        stderr.write.assert_not_called()

    def test_with_credentials_uses_the_matching_anonymous_flag(self):
        cmd = self.mod._with_credentials(["skopeo"], ("u", "p"), "--creds")
        self.assertEqual(["skopeo", "--creds=u:p"], cmd)
        cmd = self.mod._with_credentials(["skopeo"], None, "--creds")
        self.assertEqual(["skopeo", "--no-creds"], cmd)
        # copy has no --no-creds, only --src-no-creds
        cmd = self.mod._with_credentials(["skopeo", "copy"], None, "--src-creds")
        self.assertEqual(["skopeo", "copy", "--src-no-creds"], cmd)


class RegistryHttpTest(ContainerRegistrySyncTestBase):
    def setUp(self):
        super().setUp()
        patcher = patch.object(self.mod.urlrequest, "urlopen")
        self.urlopen = patcher.start()
        self.addCleanup(patcher.stop)

    def _request(self):
        return self.urlopen.call_args.args[0]

    def test_put_manifest_list_reports_the_digest_of_the_body_sent(self):
        document = {"mediaType": self.mod._OCI_INDEX, "manifests": []}

        digest, size, error = self.mod._put_manifest_list(
            "local:5000", "suse/kea", "5.2.3", document
        )

        request = self._request()
        self.assertEqual("PUT", request.get_method())
        self.assertEqual(self.mod._OCI_INDEX, request.get_header("Content-type"))
        self.assertTrue(request.full_url.endswith("/v2/suse/kea/manifests/5.2.3"))
        self.assertEqual("sha256:" + hashlib.sha256(request.data).hexdigest(), digest)
        self.assertEqual(len(request.data), size)
        self.assertIsNone(error)

    def test_put_manifest_list_reports_http_errors(self):
        self.urlopen.side_effect = urllib.error.HTTPError(
            "url", 409, "Conflict", {}, io.BytesIO(b"bad manifest")
        )
        result = self.mod._put_manifest_list(
            "local:5000", "suse/kea", "5.2.3", {"mediaType": self.mod._DOCKER_LIST}
        )
        self.assertEqual((None, None), result[:2])
        self.assertIn("HTTP 409 bad manifest", result[2])

    def test_put_manifest_list_reports_an_unreachable_registry(self):
        self.urlopen.side_effect = urllib.error.URLError("refused")
        result = self.mod._put_manifest_list(
            "local:5000", "suse/kea", "5.2.3", {"mediaType": self.mod._DOCKER_LIST}
        )
        self.assertEqual((None, None), result[:2])
        self.assertIn("Could not reach the local registry", result[2])

    def test_manifest_head_reads_digest_and_size(self):
        response = self.urlopen.return_value.__enter__.return_value
        response.headers = {
            "Docker-Content-Digest": "sha256:abc",
            "Content-Length": "9",
        }

        head = self.mod._manifest_head("local:5000", "suse/kea", "5.2.3", "type")

        self.assertEqual(("sha256:abc", 9), head)
        self.assertEqual("HEAD", self._request().get_method())

    def test_tag_manifest_accepts_both_list_types(self):
        self.mod._tag_manifest("local:5000", "suse/kea", "5.2.3")
        accept = self._request().get_header("Accept")
        self.assertIn(self.mod._DOCKER_LIST, accept)
        self.assertIn(self.mod._OCI_INDEX, accept)


class SyncImageTest(ContainerRegistrySyncTestBase):
    def setUp(self):
        super().setUp()
        self.mod._manifest_head = Mock(return_value=("sha256:local", 500))
        self.mod._put_manifest_list = Mock(return_value=("sha256:list", 700, None))
        self.mod._mirrored_tags = Mock(return_value=[])
        # Pruning is covered by PruneTest.
        self.mod._prune = Mock(return_value=[])

    def _platform_list(self, platforms):
        """A raw upstream manifest list serving the given architectures."""
        body = json.dumps(
            {
                "mediaType": "application/vnd.docker.distribution.manifest.list.v2+json",
                "manifests": [
                    {
                        "mediaType": "application/vnd.docker.distribution.manifest.v2+json",
                        "digest": f"sha256:{arch}",
                        "size": 500,
                        "platform": {"architecture": arch, "os": "linux"},
                    }
                    for arch in platforms
                ],
            }
        )
        # Raw manifests are read as bytes so the digest is computed over the
        # exact bytes the registry served.
        return Mock(returncode=0, stdout=body.encode("utf-8"), stderr=b"")

    def _plain_manifest(self, arch):
        """A raw single-image manifest plus the config that names its platform."""
        return [
            Mock(
                returncode=0,
                stderr=b"",
                stdout=json.dumps(
                    {
                        "mediaType": "application/vnd.docker.distribution.manifest.v2+json",
                        "config": {"digest": "sha256:cfg"},
                        "layers": [],
                    }
                ).encode("utf-8"),
            ),
            Mock(returncode=0, stdout=json.dumps({"architecture": arch})),
        ]

    def _sync(self, image, keep=1):
        return self.mod._sync_image(
            "registry.suse.com", None, "localhost:5000", image, keep
        )

    def test_tracked_image_advances_to_newest_in_series(self):
        # keep_previous=1 mirrors the newest two tags, not only the newest.
        self.mod._run = Mock(
            side_effect=[
                _list_tags_ok(["5.2.2", "5.2.3", "5.2.4"]),
                self._platform_list(["amd64"]),
                _copy_ok(),
                self._platform_list(["amd64"]),
                _copy_ok(),
            ]
        )
        self.mod._manifest_head = Mock(
            side_effect=[("sha256:t3", 501), ("sha256:t4", 502)]
        )

        result = self._sync(_tracked_image())

        self.assertTrue(result.success)
        self.assertEqual("5.2.4", result.tag)
        # The row records the manifest list published for the newest tag.
        self.assertEqual(("sha256:list", 700), (result.digest, result.size_bytes))
        self.assertEqual(
            [
                ("5.2.3", "amd64", "sha256:t3", 501),
                ("5.2.4", "amd64", "sha256:t4", 502),
            ],
            result.window,
        )
        self.assertIsNone(result.error)
        self.mod._prune.assert_called_once_with(
            "localhost:5000", "suse/kea", _SERIES_52, ["5.2.3", "5.2.4"]
        )

    def test_mirrored_tags_keep_the_window_from_shrinking(self):
        image = _tracked_image(tag="5.2.4")
        self.mod._mirrored_tags = Mock(return_value=["5.2.3"])
        self.mod._list_upstream_tags = Mock(
            return_value=(["5.2.2", "5.2.3", "5.2.4"], None)
        )
        self.mod._publish_tag = Mock(
            return_value=({"amd64": ("sha256:t", 500)}, "sha256:l", 700, None)
        )

        self._sync(image, keep=2)

        published = [call.args[4] for call in self.mod._publish_tag.call_args_list]
        self.assertEqual(["5.2.3", "5.2.4"], published)

    def test_copy_targets_the_digest_of_the_raw_manifest(self):
        manifest, config = self._plain_manifest("amd64")
        self.mod._run = Mock(side_effect=[manifest, config, _copy_ok()])

        self._sync(_pinned_image())

        copy_cmd = self.mod._run.call_args_list[-1].args[0]
        self.assertEqual("copy", copy_cmd[1])
        self.assertIn("--preserve-digests", copy_cmd)
        self.assertNotIn("--override-arch", copy_cmd)
        raw_digest = "sha256:" + hashlib.sha256(manifest.stdout).hexdigest()
        source, destination = [a for a in copy_cmd if a.startswith("docker://")]
        self.assertEqual(f"docker://registry.suse.com/suse/kea@{raw_digest}", source)
        # A digest destination creates no tag.
        self.assertEqual(f"docker://localhost:5000/suse/kea@{raw_digest}", destination)
        self.assertEqual(1, self.mod._put_manifest_list.call_count)

    def test_plain_manifest_upstream_resolves_to_its_own_architecture(self):
        # A single-image upstream cannot satisfy a multi-arch selection, but it
        # must not crash: only the architecture the image really is gets
        # published.
        self.mod._inspect_raw = Mock(return_value=({}, "sha256:abc", 400, None))
        self.mod._inspect_config_arch = Mock(return_value=("amd64", None))

        descriptors, error = self.mod._resolve_arch_descriptors(
            "up", None, "suse/kea", "5.2.2", ["amd64", "arm64"]
        )

        self.assertIsNone(error)
        self.assertEqual(["amd64"], list(descriptors))
        # A manifest without a mediaType is taken as a Docker one.
        self.assertEqual(self.mod._DOCKER_MANIFEST, descriptors["amd64"]["mediaType"])

    def test_index_without_media_type_is_still_an_index(self):
        manifest = {
            "mediaType": self.mod._OCI_MANIFEST,
            "digest": "sha256:a",
            "size": 5,
            "platform": {"architecture": "amd64", "os": "linux"},
        }
        self.mod._inspect_raw = Mock(
            return_value=({"manifests": [manifest]}, "sha256:abc", 400, None)
        )

        descriptors, error = self.mod._resolve_arch_descriptors(
            "up", None, "suse/kea", "5.2.2", ["amd64"]
        )

        self.assertIsNone(error)
        self.assertEqual("sha256:a", descriptors["amd64"]["digest"])

    def test_index_entries_that_are_not_linux_are_ignored(self):
        def entry(os_name, arch):
            return {
                "mediaType": self.mod._DOCKER_MANIFEST,
                "digest": f"sha256:{os_name}",
                "size": 5,
                "platform": {"architecture": arch, "os": os_name},
            }

        index = {"manifests": [entry("windows", "arm64"), entry("linux", "amd64")]}
        self.mod._inspect_raw = Mock(return_value=(index, "sha256:abc", 400, None))

        descriptors, error = self.mod._resolve_arch_descriptors(
            "up", None, "suse/kea", "5.2.2", ["arm64"]
        )

        self.assertIsNone(descriptors)
        self.assertIn("publishes none of the selected architectures", error)
        self.assertIn("it publishes amd64", error)

    def test_rejects_an_architecture_the_image_does_not_publish(self):
        # A selection is never trusted: a single-image upstream has no platform
        # list, so an unchecked selection would publish the wrong platform.
        self.mod._run = Mock(side_effect=self._plain_manifest("amd64"))

        result = self._sync(_pinned_image(arches=["arm64"]))

        self.assertFalse(result.success)
        self.assertIn("is a amd64 image", result.error)
        self.mod._put_manifest_list.assert_not_called()

    def test_mirrors_the_subset_an_index_publishes(self):
        # An older tag often ships one architecture before the others.
        image = _pinned_image(arches=["amd64", "s390x"])
        self.mod._run = Mock(
            side_effect=[self._platform_list(["amd64", "arm64"]), _copy_ok()]
        )
        self.mod._manifest_head = Mock(return_value=("sha256:amd64", 500))

        with patch("sys.stderr") as stderr:
            result = self._sync(image)

        self.assertTrue(result.success)
        self.assertEqual([("latest", "amd64", "sha256:amd64", 500)], result.window)
        self.assertIn("does not publish s390x", self.stderr_of(stderr))
        document = self.mod._put_manifest_list.call_args.args[3]
        self.assertEqual(
            ["amd64"],
            [entry["platform"]["architecture"] for entry in document["manifests"]],
        )

    def test_fails_when_an_index_publishes_none_of_the_selected_arches(self):
        self.mod._run = Mock(side_effect=[self._platform_list(["amd64", "arm64"])])

        result = self._sync(_pinned_image(arches=["s390x"]))

        self.assertFalse(result.success)
        self.assertIn("publishes none of the selected architectures", result.error)
        self.mod._put_manifest_list.assert_not_called()

    def test_publishes_one_list_entry_per_architecture(self):
        image = _pinned_image(arches=["amd64", "arm64"])
        self.mod._run = Mock(
            side_effect=[
                self._platform_list(["amd64", "arm64"]),
                _copy_ok(),
                _copy_ok(),
            ]
        )
        self.mod._manifest_head = Mock(
            side_effect=[("sha256:amd64", 500), ("sha256:arm64", 520)]
        )

        result = self._sync(image)

        self.assertTrue(result.success)
        self.assertEqual(
            [
                ("latest", "amd64", "sha256:amd64", 500),
                ("latest", "arm64", "sha256:arm64", 520),
            ],
            result.window,
        )
        document = self.mod._put_manifest_list.call_args.args[3]
        self.assertEqual(
            ["amd64", "arm64"],
            [entry["platform"]["architecture"] for entry in document["manifests"]],
        )
        self.assertEqual(
            ["sha256:amd64", "sha256:arm64"],
            [entry["digest"] for entry in document["manifests"]],
        )
        self.assertEqual([500, 520], [entry["size"] for entry in document["manifests"]])

    def test_list_type_follows_the_child_manifests(self):
        for child_types, expected in (
            ([self.mod._OCI_MANIFEST], self.mod._OCI_INDEX),
            (
                [self.mod._OCI_MANIFEST, self.mod._DOCKER_MANIFEST],
                self.mod._DOCKER_LIST,
            ),
            ([self.mod._DOCKER_MANIFEST], self.mod._DOCKER_LIST),
        ):
            with self.subTest(expected=expected, children=child_types):
                arches = [f"arch{i}" for i in range(len(child_types))]
                self.mod._resolve_arch_descriptors = Mock(
                    return_value=(
                        {
                            arch: {
                                "mediaType": media_type,
                                "digest": f"sha256:{arch}",
                                "platform": {"architecture": arch, "os": "linux"},
                            }
                            for arch, media_type in zip(arches, child_types)
                        },
                        None,
                    )
                )
                self.mod._copy_by_digest = Mock(return_value=None)

                self.mod._publish_tag(
                    "up", None, "localhost:5000", "suse/kea", "5.2.3", arches
                )

                document = self.mod._put_manifest_list.call_args.args[3]
                self.assertEqual(expected, document["mediaType"])

    def test_fails_when_the_local_registry_does_not_serve_the_copy(self):
        self.mod._run = Mock(side_effect=[self._platform_list(["amd64"]), _copy_ok()])
        self.mod._manifest_head = Mock(return_value=(None, None))

        result = self._sync(_pinned_image())

        self.assertFalse(result.success)
        self.assertIn("does not serve it", result.error)
        self.mod._put_manifest_list.assert_not_called()

    def test_fails_when_no_architecture_is_selected(self):
        self.mod._run = Mock()

        result = self._sync(_pinned_image(arches=[]))

        self.assertFalse(result.success)
        self.assertIn("No architectures are selected", result.error)
        self.mod._run.assert_not_called()

    def test_tracked_image_fails_when_no_tag_matches(self):
        self.mod._run = Mock(side_effect=[_list_tags_ok(["6.0.1"])])

        result = self._sync(_tracked_image())

        self.assertFalse(result.success)
        self.assertEqual("5.2.2", result.tag)
        self.assertEqual((), result.window)
        self.assertIn("matches", result.error)

    def test_tracked_image_fails_when_upstream_is_unreadable(self):
        self.mod._run = Mock(return_value=Mock(returncode=1, stderr="boom"))

        result = self._sync(_tracked_image())

        self.assertFalse(result.success)
        self.assertIn("Could not list tags", result.error)

    def test_copy_failure_publishes_nothing(self):
        self.mod._run = Mock(
            side_effect=[
                _list_tags_ok(["5.2.3", "5.2.4"]),
                self._platform_list(["amd64"]),
                Mock(returncode=1, stdout="", stderr="denied"),
            ]
        )

        result = self._sync(_tracked_image(tag="5.2.3"))

        self.assertFalse(result.success)
        self.assertEqual("denied", result.error)
        # A tag is only published once every architecture is in place.
        self.mod._put_manifest_list.assert_not_called()

    def test_architecture_dropped_from_the_window_is_reported(self):
        # Retention counts tags, not architectures. 5.2.1 was the only tag
        # publishing arm64; once it leaves the window, arm64 goes with it.
        image = _tracked_image(tag="5.2.1", arches=["amd64", "arm64"])
        self.mod._mirrored_tags = Mock(return_value=["5.2.1"])
        self.mod._list_upstream_tags = Mock(
            return_value=(["5.2.1", "5.2.2", "5.2.3"], None)
        )
        # Upstream only publishes amd64 from 5.2.2 onwards.
        self.mod._run = Mock(
            side_effect=[self._platform_list(["amd64"]), self._platform_list(["amd64"])]
        )
        self.mod._manifest_head = Mock(
            side_effect=[("sha256:t2", 500), ("sha256:t3", 500)]
        )
        self.mod._copy_by_digest = Mock(return_value=None)
        self.mod._prune = Mock(return_value=["5.2.1"])

        with patch("sys.stderr") as stderr:
            result = self._sync(image)

        # Losing an architecture is accepted, not an error.
        self.assertTrue(result.success)
        self.assertEqual("5.2.3", result.tag)
        self.assertEqual(
            [
                ("5.2.2", "amd64", "sha256:t2", 500),
                ("5.2.3", "amd64", "sha256:t3", 500),
            ],
            result.window,
        )
        self.assertEqual(["5.2.1"], result.pruned)
        messages = self.stderr_of(stderr)
        self.assertIn("no longer serves arm64", messages)
        self.assertIn("no retained tag publishes it", messages)


class PruneTest(ContainerRegistrySyncTestBase):
    def setUp(self):
        super().setUp()
        self.mod._manifest_head = Mock(return_value=("sha256:keep", 400))

    def _prune(self, kept):
        return self.mod._prune("localhost:5000", "suse/kea", _SERIES_52, kept=kept)

    def _commands(self, verb):
        return [
            call.args[0]
            for call in self.mod._run.call_args_list
            if call.args[0][1] == verb
        ]

    def _kept_and_old_digests(self):
        # The kept tag and the others are different images.
        self.mod._manifest_head = Mock(
            side_effect=lambda _reg, _repo, ref, _mt: (
                ("sha256:keep", 400) if ref == "5.2.3" else ("sha256:old", 400)
            )
        )

    def test_prune_deletes_tags_of_the_series_that_are_no_longer_kept(self):
        self.mod._run = Mock(
            side_effect=[
                _list_tags_ok(["5.2.2", "5.2.3", "3.0", "latest"]),
                _copy_ok(),
            ]
        )
        self._kept_and_old_digests()

        self.assertEqual(["5.2.2"], self._prune(["5.2.3"]))
        self.assertIn(
            "docker://localhost:5000/suse/kea:5.2.2", self._commands("delete")[0]
        )

    def test_prune_leaves_tags_outside_the_series_alone(self):
        # A pinned "3.0" row or anything else sharing the repository path.
        self.mod._run = Mock(side_effect=[_list_tags_ok(["5.2.3", "3.0", "latest"])])
        self._kept_and_old_digests()

        self.assertEqual([], self._prune(["5.2.3"]))
        self.assertEqual([], self._commands("delete"))

    def test_a_failed_delete_is_not_reported_as_pruned(self):
        self.mod._run = Mock(
            side_effect=[
                _list_tags_ok(["5.2.2", "5.2.3"]),
                Mock(returncode=1, stdout="", stderr="no"),
            ]
        )
        self._kept_and_old_digests()

        with patch("sys.stderr"):
            self.assertEqual([], self._prune(["5.2.3"]))

    def test_prune_skips_tags_sharing_a_digest_with_a_kept_tag(self):
        # Registries delete by manifest digest, so deleting an alias would take
        # the tag we are keeping with it.
        self.mod._run = Mock(side_effect=[_list_tags_ok(["5.2.3", "5.2.4"])])

        self.assertEqual([], self._prune(["5.2.4"]))
        self.assertEqual([], self._commands("delete"))

    def test_prune_aborts_when_a_kept_tag_cannot_be_resolved(self):
        # An old tag sharing the unreadable kept tag's digest would take it
        # with it when deleted.
        self.mod._run = Mock(side_effect=[_list_tags_ok(["5.2.3", "5.2.4"])])
        self.mod._manifest_head = Mock(
            side_effect=lambda _reg, _repo, ref, _mt: (
                (None, None) if ref == "5.2.4" else ("sha256:shared", 400)
            )
        )

        self.assertEqual([], self._prune(["5.2.4"]))
        self.assertEqual([], self._commands("delete"))

    def test_prune_deletes_each_manifest_only_once(self):
        # Two stale tags naming the same manifest: deleting the first removes
        # the manifest for both.
        self.mod._run = Mock(side_effect=[_list_tags_ok(["5.2.1", "5.2.2", "5.2.4"])])
        gone = set()

        def head(*args):
            ref = args[2]
            if ref in gone:
                return (None, None)
            return ("sha256:keep" if ref == "5.2.4" else "sha256:dup", 400)

        def delete(*args):
            gone.add(args[2])
            return True

        self.mod._manifest_head = Mock(side_effect=head)
        self.mod._delete_local_tag = Mock(side_effect=delete)

        self.assertEqual(["5.2.1"], self._prune(["5.2.4"]))
        self.assertEqual(1, self.mod._delete_local_tag.call_count)


class SyncRegistryTest(ContainerRegistrySyncTestBase):
    def setUp(self):
        super().setUp()
        # Reading the arch set costs its own query; stub it.
        self.mod._image_arches = Mock(return_value=["amd64"])

    def _cursors(self, images, uri="registry.opensuse.org", creds_id=None):
        registry_cursor = MagicMock()
        registry_cursor.fetchone_dict.return_value = {"uri": uri, "creds_id": creds_id}
        images_cursor = MagicMock()
        images_cursor.fetchall_dict.return_value = images
        return [registry_cursor, images_cursor]

    def _success(self, tag="5.2.4", digest="sha256:aaa", size=3000):
        return self.mod.SyncResult(
            True, tag, digest, size, [(tag, "amd64", digest, size)]
        )

    def test_no_such_registry(self):
        self.mod.rhnSQL.prepare.return_value.fetchone_dict.return_value = None
        self.mod.systemExit = Mock(side_effect=SystemExit)

        self.assertRaises(SystemExit, self.mod.sync_registry, 999, "localhost:5000")
        self.mod.systemExit.assert_called_once_with(
            1, "No such container registry: 999"
        )

    def test_counts_failures_and_persists_success(self):
        update_ok, delete_tags, insert_tag, update_failed = (
            MagicMock(),
            MagicMock(),
            MagicMock(),
            MagicMock(),
        )
        self.mod.rhnSQL.prepare.side_effect = self._cursors(
            [_tracked_image(), _tracked_image(id=2)]
        ) + [update_ok, delete_tags, insert_tag, update_failed]
        self.mod._sync_image = Mock(
            side_effect=[
                self._success(),
                self.mod.SyncResult(False, "5.2.2", error="boom"),
            ]
        )

        with patch("sys.stderr") as stderr:
            failures = self.mod.sync_registry(1, "localhost:5000")

        self.assertEqual(1, failures)
        update_ok.execute.assert_called_once_with(
            id=1, tag="5.2.4", digest="sha256:aaa", size_bytes=3000
        )
        delete_tags.execute.assert_called_once_with(image_id=1)
        insert_tag.execute.assert_called_once_with(
            image_id=1, tag="5.2.4", arch="amd64", digest="sha256:aaa", size_bytes=3000
        )
        update_failed.execute.assert_called_once_with(id=2, error_message="boom")
        # Each image is committed on its own.
        self.assertEqual(2, self.mod.rhnSQL.commit.call_count)
        self.assertIn(
            "Failed to sync suse/kea:5.2.2 (amd64): boom", self.stderr_of(stderr)
        )

    def test_retries_with_the_next_credential_on_auth_failure(self):
        self.mod.rhnSQL.prepare.side_effect = self._cursors([_tracked_image()]) + [
            MagicMock(),
            MagicMock(),
            MagicMock(),
        ]
        self.mod._resolve_credentials = Mock(
            return_value=[("first", "p1"), ("second", "p2")]
        )
        self.mod._sync_image = Mock(
            side_effect=[
                self.mod.SyncResult(
                    False, "5.2.2", error="unauthorized: authentication required"
                ),
                self._success(),
            ]
        )

        failures = self.mod.sync_registry(1, "localhost:5000")

        self.assertEqual(0, failures)
        self.assertEqual(2, self.mod._sync_image.call_count)
        self.assertEqual(
            ("second", "p2"), self.mod._sync_image.call_args_list[1].args[1]
        )

    def test_reports_failure_when_no_credential_works(self):
        update_failed = MagicMock()
        self.mod.rhnSQL.prepare.side_effect = self._cursors([_tracked_image()]) + [
            update_failed
        ]
        self.mod._resolve_credentials = Mock(return_value=[("only", "p1")])
        self.mod._sync_image = Mock(
            return_value=self.mod.SyncResult(
                False, "5.2.2", error="denied: access denied"
            )
        )

        failures = self.mod.sync_registry(1, "localhost:5000")

        self.assertEqual(1, failures)
        self.assertEqual(
            "No configured credentials grant access to this image",
            update_failed.execute.call_args.kwargs["error_message"],
        )
        self.mod.rhnSQL.commit.assert_called_once()

    def test_anonymous_pull_is_not_retried_and_records_the_real_error(self):
        update_failed = MagicMock()
        self.mod.rhnSQL.prepare.side_effect = self._cursors([_tracked_image()]) + [
            update_failed
        ]
        error = "unauthorized: authentication required"
        self.mod._sync_image = Mock(
            return_value=self.mod.SyncResult(False, "5.2.2", error=error)
        )

        failures = self.mod.sync_registry(1, "localhost:5000")

        self.assertEqual(1, failures)
        self.assertEqual(1, self.mod._sync_image.call_count)
        update_failed.execute.assert_called_once_with(id=1, error_message=error)

    def test_marks_every_image_failed_when_the_credential_row_is_gone(self):
        # An old "success" must not stand for a registry nobody can pull from.
        update_failed = MagicMock()
        self.mod.rhnSQL.prepare.side_effect = self._cursors(
            [_tracked_image(), _tracked_image(id=2)],
            uri="registry.suse.com",
            creds_id=99,
        ) + [update_failed, update_failed]
        self.mod._lookup_credentials = Mock(return_value=None)
        self.mod._sync_image = Mock()

        failures = self.mod.sync_registry(1, "localhost:5000")

        self.assertEqual(2, failures)
        self.assertEqual(2, update_failed.execute.call_count)
        self.assertIn(
            "no longer exists",
            update_failed.execute.call_args.kwargs["error_message"],
        )
        self.mod._sync_image.assert_not_called()
        self.mod.rhnSQL.commit.assert_called_once()

    def test_an_unexpected_error_fails_that_image_and_the_run_goes_on(self):
        update_failed, update_ok = MagicMock(), MagicMock()
        self.mod.rhnSQL.prepare.side_effect = self._cursors(
            [_tracked_image(), _tracked_image(id=2)]
        ) + [update_failed, update_ok, MagicMock(), MagicMock()]
        self.mod._sync_image = Mock(side_effect=[RuntimeError("boom"), self._success()])

        with patch("sys.stderr"):
            failures = self.mod.sync_registry(1, "localhost:5000")

        self.assertEqual(1, failures)
        self.mod.rhnSQL.rollback.assert_called_once()
        update_failed.execute.assert_called_once_with(
            id=1, error_message="Unexpected error: boom"
        )
        self.assertEqual(2, update_ok.execute.call_args.kwargs["id"])
        self.assertEqual(2, self.mod.rhnSQL.commit.call_count)

    def test_a_row_keep_count_overrides_the_default_even_when_zero(self):
        images = [
            _tracked_image(keep_previous_count=0),
            _tracked_image(id=2, keep_previous_count=3),
            _tracked_image(id=3),
        ]
        self.mod.rhnSQL.prepare.side_effect = self._cursors(images) + [
            MagicMock() for _ in range(9)
        ]
        self.mod._sync_image = Mock(return_value=self._success())

        self.mod.sync_registry(1, "localhost:5000", keep_previous=1)

        keeps = [call.args[4] for call in self.mod._sync_image.call_args_list]
        self.assertEqual([0, 3, 1], keeps)

    def test_filters_by_image_ids(self):
        cursors = self._cursors([_tracked_image(id=2)])
        self.mod.rhnSQL.prepare.side_effect = cursors + [
            MagicMock(),
            MagicMock(),
            MagicMock(),
        ]
        self.mod._sync_image = Mock(return_value=self._success())

        failures = self.mod.sync_registry(1, "localhost:5000", [2])

        self.assertEqual(0, failures)
        cursors[1].execute.assert_called_once_with(p_0=2, registry_id=1)


class CommandLineTest(ContainerRegistrySyncTestBase):
    def _main(self, *args):
        with patch("sys.argv", ["uyuni-container-registry-sync", *args]):
            return self.mod.main()

    def test_requires_registry_id(self):
        self.mod.systemExit = Mock(side_effect=SystemExit)
        self.assertRaises(SystemExit, self._main)
        self.mod.systemExit.assert_called_once_with(1, "--registry-id is required.")

    def test_rejects_negative_keep_previous_count(self):
        self.mod.systemExit = Mock(side_effect=SystemExit)
        self.assertRaises(
            SystemExit, self._main, "--registry-id", "7", "--keep-previous-count", "-1"
        )
        self.mod.systemExit.assert_called_once_with(
            1, "--keep-previous-count cannot be negative."
        )

    def test_initializes_and_closes_db(self):
        self.mod.sync_registry = Mock(return_value=0)

        self.assertEqual(0, self._main("--registry-id", "7"))

        self.mod.rhnSQL.initDB.assert_called_once()
        self.mod.rhnSQL.closeDB.assert_called_once()
        self.mod.sync_registry.assert_called_once_with(
            7, self.mod.DEFAULT_LOCAL_REGISTRY, None, 1
        )

    def test_passes_repeatable_image_ids_and_keep_previous(self):
        self.mod.sync_registry = Mock(return_value=0)

        self._main(
            "--registry-id",
            "7",
            "--image-id",
            "2",
            "--image-id",
            "5",
            "--keep-previous-count",
            "2",
        )

        self.mod.sync_registry.assert_called_once_with(
            7, self.mod.DEFAULT_LOCAL_REGISTRY, [2, 5], 2
        )

    def test_returns_1_on_failures(self):
        self.mod.sync_registry = Mock(return_value=2)
        self.assertEqual(1, self._main("--registry-id", "7"))


if __name__ == "__main__":
    unittest.main()
