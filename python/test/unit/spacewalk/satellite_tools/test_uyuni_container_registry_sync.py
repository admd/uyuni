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
        "arches": ["amd64"],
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

    def test_derive_pattern_keeps_a_non_numeric_suffix(self):
        # A flavour suffix names a different series, and the pattern must match
        # the tag it was derived from or the window would exclude its own start.
        # pylint: disable-next=protected-access
        pattern = self.mod.derive_tag_pattern("5.2.2-alpine")
        # pylint: disable-next=protected-access
        self.assertTrue(self.mod._matches(pattern, "5.2.2-alpine"))
        # pylint: disable-next=protected-access
        self.assertTrue(self.mod._matches(pattern, "5.2.3-alpine"))
        # pylint: disable-next=protected-access
        self.assertFalse(self.mod._matches(pattern, "5.2.3"))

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

    def test_matches_tolerates_a_missing_pattern(self):
        # A pinned row has no pattern; that must read as "no match" rather
        # than crashing the whole sync with a TypeError.
        # pylint: disable-next=protected-access
        self.assertFalse(self.mod._matches(None, "5.2.2"))
        # pylint: disable-next=protected-access
        self.assertFalse(self.mod._matches("", "5.2.2"))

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

    def test_explicit_from_tag_is_not_pulled_back_by_mirrored_tags(self):
        # Asking to start at a later tag is the administrator's decision; the
        # older tags already mirrored must not drag the floor back down.
        image = _tracked_image(tag="5.2.2")
        image["tag_pattern"] = self.mod.derive_tag_pattern("5.2.2")

        self.assertEqual(
            ["5.2.5"],
            self.mod._tracked_range(
                image,
                ["5.2.2", "5.2.3", "5.2.4", "5.2.5"],
                1,
                "5.2.5",
                ["5.2.2", "5.2.3"],
            ),
        )

    def test_negative_keep_previous_does_not_mirror_the_whole_series(self):
        # A -1 in the database would otherwise turn the slice into "everything
        # from the start".
        # pylint: disable-next=protected-access
        self.assertEqual(
            0, self.mod._effective_keep_previous({"keep_previous_count": -1}, 1)
        )
        # pylint: disable-next=protected-access
        self.assertEqual(
            3, self.mod._effective_keep_previous({"keep_previous_count": 3}, 1)
        )
        # pylint: disable-next=protected-access
        self.assertEqual(
            1, self.mod._effective_keep_previous({"keep_previous_count": None}, 1)
        )

    def test_no_match_returns_empty(self):
        self.assertEqual([], self._range(["6.0.1"], "5.2.2", 1))

    def test_window_does_not_collapse_when_the_stored_tag_has_advanced(self):
        # The row's tag is rewritten with the newest tag on every sync, so
        # flooring the window on it dropped one previously kept tag per run.
        # Anchoring on the oldest already-mirrored tag keeps the window stable.
        upstream = ["5.1.4", "5.1.5", "5.1.6"]
        image = _tracked_image(tag="5.1.6")
        image["tag_pattern"] = self.mod.derive_tag_pattern("5.1.6")

        # First sync: 5.1.5 and 5.1.6 are mirrored.
        self.assertEqual(
            ["5.1.5", "5.1.6"],
            self.mod._tracked_range(image, upstream, 1, None, ["5.1.5", "5.1.6"]),
        )
        # Second sync must yield the same window, not a shrinking one.
        self.assertEqual(
            ["5.1.5", "5.1.6"],
            self.mod._tracked_range(image, upstream, 1, None, ["5.1.5", "5.1.6"]),
        )

    def test_window_keeps_the_requested_count_as_the_series_grows(self):
        upstream = ["5.1.4", "5.1.5", "5.1.6", "5.1.7"]
        image = _tracked_image(tag="5.1.7")
        image["tag_pattern"] = self.mod.derive_tag_pattern("5.1.7")

        self.assertEqual(
            ["5.1.6", "5.1.7"],
            self.mod._tracked_range(image, upstream, 1, None, ["5.1.5", "5.1.6"]),
        )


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

    def test_resolve_credentials_fails_when_the_named_row_is_gone(self):
        # Falling back to an anonymous pull would turn a broken configuration
        # into a confusing "denied" from the registry.
        self.mod.rhnSQL.prepare.return_value.fetchone_dict.return_value = None
        with self.assertRaises(LookupError):
            # pylint: disable-next=protected-access
            self.mod._resolve_credentials("registry.suse.com", 42)

    def test_auth_failure_detection(self):
        # pylint: disable-next=protected-access
        self.assertTrue(
            self.mod._is_auth_failure("unauthorized: authentication required")
        )
        # pylint: disable-next=protected-access
        self.assertTrue(
            self.mod._is_auth_failure(
                "denied: requested access to the resource is denied"
            )
        )
        # pylint: disable-next=protected-access
        self.assertFalse(self.mod._is_auth_failure("manifest unknown"))

    def test_auth_failure_ignores_non_credential_denials(self):
        # A local permission error or a TLS policy failure is not something a
        # different credential can fix, so it must not trigger the fallback.
        # pylint: disable-next=protected-access
        self.assertFalse(self.mod._is_auth_failure("permission denied opening /tmp/x"))
        # pylint: disable-next=protected-access
        self.assertFalse(
            self.mod._is_auth_failure("x509: certificate denied by policy")
        )

    def test_run_caps_a_hanging_command(self):
        # pylint: disable-next=protected-access
        self.mod.subprocess.run = Mock(
            side_effect=self.mod.subprocess.TimeoutExpired(cmd="skopeo", timeout=1)
        )
        # pylint: disable-next=protected-access
        result = self.mod._run(["skopeo", "copy"], timeout=1)
        self.assertEqual(124, result.returncode)
        self.assertIn("timed out", result.stderr)

    def test_run_returns_bytes_on_timeout_when_bytes_are_requested(self):
        # A bytes-mode caller decodes stderr, so handing it text would raise
        # instead of reporting the timeout.
        # pylint: disable-next=protected-access
        self.mod.subprocess.run = Mock(
            side_effect=self.mod.subprocess.TimeoutExpired(cmd="skopeo", timeout=1)
        )
        # pylint: disable-next=protected-access
        result = self.mod._run(["skopeo", "inspect"], encoding=None, timeout=1)
        self.assertIsInstance(result.stdout, bytes)
        self.assertIsInstance(result.stderr, bytes)

    def test_inspect_raw_reports_a_timeout_instead_of_crashing(self):
        # pylint: disable-next=protected-access
        self.mod.subprocess.run = Mock(
            side_effect=self.mod.subprocess.TimeoutExpired(cmd="skopeo", timeout=1)
        )
        # pylint: disable-next=protected-access
        raw, digest, size, error = self.mod._inspect_raw("up/suse/kea:5.2.2")
        self.assertIsNone(raw)
        self.assertIsNone(digest)
        self.assertIsNone(size)
        self.assertIn("timed out", error)

    def test_a_corrupt_stored_password_is_reported_not_crashed(self):
        # A password that is not valid base64 is a configuration fault, so it
        # has to reach the per-image handler as a LookupError, not escape as an
        # opaque decode error.
        # pylint: disable-next=protected-access
        with self.assertRaises(LookupError):
            self.mod._decode_password("!!!not-base64!!!")

    def test_a_missing_stored_password_is_reported_not_crashed(self):
        # pylint: disable-next=protected-access
        with self.assertRaises(LookupError):
            self.mod._decode_password(None)

    def test_an_unusable_scc_credential_does_not_hide_the_usable_ones(self):
        # SCC credentials are shared, so one corrupt row must not stop the
        # valid ones from being tried.
        self.mod.rhnSQL.prepare.return_value.fetchall_dict.return_value = [
            {"username": "good", "password": _encode("secret")},
            {"username": "bad", "password": "!!!nope!!!"},
        ]
        # pylint: disable-next=protected-access
        self.assertEqual([("good", "secret")], self.mod._lookup_scc_credentials())

    def test_no_scc_credential_at_all_is_reported_clearly(self):
        # Nothing was tried, so the message must not suggest the registry
        # refused access.
        self.mod.rhnSQL.prepare.return_value.fetchall_dict.return_value = []
        with self.assertRaises(LookupError) as raised:
            # pylint: disable-next=protected-access
            self.mod._lookup_scc_credentials()
        self.assertIn("No usable SCC credential", str(raised.exception))

    def test_every_scc_credential_unusable_is_reported_clearly(self):
        # The rows exist but none can be used: saying "none is configured"
        # would send the administrator after a subscription problem instead of
        # a broken password.
        self.mod.rhnSQL.prepare.return_value.fetchall_dict.return_value = [
            {"username": "one", "password": None},
            {"username": "two", "password": "!!!nope!!!"},
        ]
        with self.assertRaises(LookupError) as raised:
            # pylint: disable-next=protected-access
            self.mod._lookup_scc_credentials()
        self.assertIn(
            "every stored password is missing or unreadable", str(raised.exception)
        )

    def test_a_local_tag_listing_failure_is_reported(self):
        # Returning an empty list silently would skip pruning without a trace.
        self.mod._run = Mock(
            return_value=Mock(returncode=1, stdout="", stderr="timed out")
        )
        with patch("sys.stderr") as stderr:
            # pylint: disable-next=protected-access
            self.assertEqual([], self.mod._list_local_tags("local:5000", "suse/kea"))
        self.assertIn("timed out", stderr.write.call_args.args[0])

    def test_with_credentials_forces_no_creds_when_anonymous(self):
        # pylint: disable-next=protected-access
        cmd = self.mod._with_credentials(["skopeo"], None, "--creds")
        self.assertIn("--no-creds", cmd)
        # pylint: disable-next=protected-access
        cmd = self.mod._with_credentials(["skopeo"], ("u", "p"), "--creds")
        self.assertIn("--creds=u:p", cmd)
        self.assertNotIn("--no-creds", cmd)

    def test_anonymous_switch_mirrors_the_prefixed_credential_flag(self):
        # skopeo copy has no --no-creds, only --src-no-creds and
        # --dest-no-creds. Passing the plain flag makes the copy fail with
        # "unknown flag", which no amount of mocking would reveal.
        # pylint: disable-next=protected-access
        cmd = self.mod._with_credentials(["skopeo", "copy"], None, "--src-creds")
        self.assertIn("--src-no-creds", cmd)
        self.assertNotIn("--no-creds", cmd)
        # pylint: disable-next=protected-access
        cmd = self.mod._with_credentials(["skopeo", "copy"], None, "--dest-creds")
        self.assertIn("--dest-no-creds", cmd)
        self.assertNotIn("--no-creds", cmd)


class SyncImageTest(ContainerRegistrySyncTestBase):
    def setUp(self):
        super().setUp()
        # The registry HTTP calls are exercised through their own helpers, so
        # the sync tests patch them out and count them where relevant.
        self.mod._manifest_head = Mock(return_value=("sha256:local", 500))
        self.mod._put_manifest_list = Mock(return_value=("sha256:list", 700, None))
        self.mod._mirrored_tags = Mock(return_value=[])
        # Pruning is covered by PruneTest; keeping it out of the side effects
        # here means these tests describe only the mirroring sequence.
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

    def test_tracked_image_advances_to_newest_in_series(self):
        image = _tracked_image()
        # keep_previous=1 keeps the newest two tags (5.2.3 and 5.2.4),
        # mirroring the whole window rather than only the newest tag.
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
            side_effect=[
                ("sha256:t3", 500),
                ("sha256:t4", 500),
                # the published list of the newest tag
                ("sha256:list", 700),
            ]
        )

        result = self.mod._sync_image(
            "registry.suse.com", None, "localhost:5000", image, 1
        )

        success, tag, _, _, window, error = result[:6]
        self.assertTrue(success)
        self.assertEqual("5.2.4", tag)
        self.assertEqual(
            [
                ("5.2.3", "amd64", "sha256:t3", 500),
                ("5.2.4", "amd64", "sha256:t4", 500),
            ],
            window,
        )
        self.assertIsNone(error)

    def test_copy_targets_a_digest_and_creates_no_tag(self):
        image = _tracked_image(track_latest=False, tag="latest", tag_pattern=None)
        self.mod._run = Mock(side_effect=self._plain_manifest("amd64") + [_copy_ok()])

        self.mod._sync_image("registry.suse.com", None, "localhost:5000", image, 1)

        copy_cmd = next(
            call.args[0]
            for call in self.mod._run.call_args_list
            if len(call.args[0]) > 1 and call.args[0][1] == "copy"
        )
        # Addressing the destination by digest is what avoids an arch-suffixed
        # tag while keeping the upstream digest intact.
        self.assertIn("--preserve-digests", copy_cmd)
        self.assertIn("--remove-signatures", copy_cmd)
        self.assertIn("--src-tls-verify=false", copy_cmd)
        self.assertNotIn("--override-arch", copy_cmd)
        urls = [arg for arg in copy_cmd if arg.startswith("docker://")]
        # The source names the digest resolved from the upstream manifest.
        self.assertIn("@sha256:", urls[0])
        # The destination is a digest reference too, so no tag is created.
        destination = urls[1].split("docker://", 1)[1]
        self.assertEqual("localhost:5000/suse/kea", destination.split("@")[0])
        self.assertIn("@sha256:", destination)
        self.assertNotIn(":", destination.split("@")[0].rsplit("/", 1)[-1])
        self.assertEqual(1, self.mod._put_manifest_list.call_count)

    def test_plain_manifest_upstream_resolves_to_its_own_architecture(self):
        # A single-image upstream cannot satisfy a multi-arch selection, but it
        # must not crash: only the architecture the image really is gets
        # published.
        self.mod._inspect_raw = Mock(
            return_value=(
                {"mediaType": self.mod._DOCKER_MANIFEST},
                "sha256:abc",
                400,
                None,
            )
        )
        self.mod._inspect_config_arch = Mock(return_value=("amd64", None))

        descriptors, error = self.mod._resolve_arch_descriptors(
            "up", None, "suse/kea", "5.2.2", ["amd64", "arm64"]
        )

        self.assertIsNone(error)
        self.assertEqual(["amd64"], list(descriptors))

    def test_rejects_an_architecture_the_image_does_not_publish(self):
        # A selection is never trusted: a single-image upstream has no platform
        # list, so an unchecked selection would publish the wrong platform.
        image = _tracked_image(
            track_latest=False, tag="latest", tag_pattern=None, arches=["arm64"]
        )
        self.mod._run = Mock(side_effect=self._plain_manifest("amd64"))

        result = self.mod._sync_image(
            "registry.suse.com", None, "localhost:5000", image, 1
        )

        self.assertFalse(result[0])
        self.assertIn("is a amd64 image", result[5])
        self.mod._put_manifest_list.assert_not_called()

    def test_mirrors_the_subset_an_index_publishes(self):
        # An older tag often ships one architecture before the others. It is
        # mirrored with what it has rather than failing the whole series.
        image = _tracked_image(
            track_latest=False,
            tag="latest",
            tag_pattern=None,
            arches=["amd64", "s390x"],
        )
        self.mod._run = Mock(
            side_effect=[self._platform_list(["amd64", "arm64"]), _copy_ok()]
        )
        self.mod._manifest_head = Mock(
            side_effect=[("sha256:amd64", 500), ("sha256:list", 700)]
        )

        result = self.mod._sync_image(
            "registry.suse.com", None, "localhost:5000", image, 1
        )

        self.assertTrue(result[0])
        # Only the architecture upstream actually publishes is recorded, so a
        # missing (tag, arch) row on a successful sync means "not upstream".
        self.assertEqual([("latest", "amd64", "sha256:amd64", 500)], result[4])

        document = self.mod._put_manifest_list.call_args.args[3]
        self.assertEqual(
            ["amd64"],
            [entry["platform"]["architecture"] for entry in document["manifests"]],
        )

    def test_fails_when_an_index_publishes_none_of_the_selected_arches(self):
        image = _tracked_image(
            track_latest=False, tag="latest", tag_pattern=None, arches=["s390x"]
        )
        self.mod._run = Mock(side_effect=[self._platform_list(["amd64", "arm64"])])

        result = self.mod._sync_image(
            "registry.suse.com", None, "localhost:5000", image, 1
        )

        self.assertFalse(result[0])
        self.assertIn("publishes none of the selected architectures", result[5])
        self.mod._put_manifest_list.assert_not_called()

    def test_publishes_one_list_entry_per_architecture(self):
        # A pinned image mirrors exactly one tag.
        image = _tracked_image(
            track_latest=False,
            tag="latest",
            tag_pattern=None,
            arches=["amd64", "arm64"],
        )
        self.mod._run = Mock(
            side_effect=[
                self._platform_list(["amd64", "arm64"]),
                _copy_ok(),
                _copy_ok(),
            ]
        )
        self.mod._manifest_head = Mock(
            side_effect=[
                ("sha256:amd64", 500),
                ("sha256:arm64", 520),
                ("sha256:list", 800),
            ]
        )
        result = self.mod._sync_image(
            "registry.suse.com", None, "localhost:5000", image, 1
        )

        self.assertTrue(result[0])
        self.assertEqual(
            [
                ("latest", "amd64", "sha256:amd64", 500),
                ("latest", "arm64", "sha256:arm64", 520),
            ],
            result[4],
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

    def test_copy_failure_publishes_nothing(self):
        image = _tracked_image(tag="5.2.3")
        self.mod._run = Mock(
            side_effect=[
                _list_tags_ok(["5.2.3", "5.2.4"]),
                self._platform_list(["amd64"]),
                Mock(returncode=1, stdout="", stderr="denied"),
            ]
        )

        result = self.mod._sync_image(
            "registry.suse.com", None, "localhost:5000", image, 1
        )

        self.assertFalse(result[0])
        self.assertEqual("denied", result[5])
        # A tag is only published once every architecture is in place.
        self.mod._put_manifest_list.assert_not_called()

    def test_architecture_dropped_from_the_window_is_reported(self):
        # Retention counts tags, not architectures. 5.2.1 was the only tag
        # publishing arm64; once it leaves the window, arm64 goes with it. The
        # sync still succeeds, but the loss is logged rather than silent.
        image = _tracked_image(
            tag="5.2.1", arches=["amd64", "arm64"], keep_previous_count=None
        )
        self.mod._mirrored_tags = Mock(return_value=["5.2.1"])
        self.mod._list_upstream_tags = Mock(
            return_value=(["5.2.1", "5.2.2", "5.2.3"], None)
        )
        # Upstream only publishes amd64 from 5.2.2 onwards.
        self.mod._run = Mock(
            side_effect=[self._platform_list(["amd64"]), self._platform_list(["amd64"])]
        )
        self.mod._manifest_head = Mock(
            side_effect=[
                ("sha256:t2", 500),
                ("sha256:l2", 700),
                ("sha256:t3", 500),
                ("sha256:l3", 700),
            ]
        )
        # The copy itself is covered elsewhere; it must not consume _run's
        # side effects here.
        self.mod._copy_by_digest = Mock(return_value=None)
        # Pruning is covered by PruneTest; here it only has to confirm which tag
        # the window dropped.
        self.mod._prune = Mock(return_value=["5.2.1"])

        with patch("sys.stderr") as stderr:
            result = self.mod._sync_image(
                "registry.suse.com", None, "localhost:5000", image, 1
            )

        # The sync succeeds: losing an architecture is accepted, not an error.
        self.assertTrue(result[0])
        self.assertEqual("5.2.3", result[1])

        window = result[4]
        # No arm64 rows survive: 5.2.1 was pruned with them.
        self.assertEqual({"amd64"}, {arch for _, arch, _, _ in window})

        # 5.2.1 is pruned because the window no longer keeps it.
        self.assertEqual(["5.2.1"], result[6])

        messages = " ".join(call.args[0] for call in stderr.write.call_args_list)
        self.assertIn("no longer serves arm64", messages)
        self.assertIn("no retained tag publishes it", messages)


class PruneTest(ContainerRegistrySyncTestBase):
    def setUp(self):
        super().setUp()
        self.mod._manifest_head = Mock(return_value=("sha256:keep", 400))

    def test_prune_deletes_tags_of_the_series_that_are_no_longer_kept(self):
        # pylint: disable-next=protected-access
        self.mod._run = Mock(
            side_effect=[
                _list_tags_ok(["5.2.2", "5.2.3", "3.0", "latest"]),
                Mock(returncode=0, stdout="", stderr=""),
            ]
        )
        # The kept tag and the pruned one are different images.
        self.mod._manifest_head = Mock(
            side_effect=lambda _reg, _repo, ref, _mt: (
                ("sha256:keep", 400) if ref == "5.2.3" else ("sha256:old", 400)
            )
        )

        # pylint: disable-next=protected-access
        pruned = self.mod._prune(
            "localhost:5000", "suse/kea", r"^5\.2\.\d+(-\d+)?$", kept=["5.2.3"]
        )

        self.assertEqual(["5.2.2"], pruned)
        # pylint: disable-next=protected-access
        delete_cmd = self.mod._run.call_args_list[-1].args[0]
        self.assertIn("docker://localhost:5000/suse/kea:5.2.2", delete_cmd)

    def test_prune_leaves_tags_outside_the_series_alone(self):
        # A pinned "3.0" row or anything else sharing the repository path.
        # pylint: disable-next=protected-access
        self.mod._run = Mock(side_effect=[_list_tags_ok(["5.2.3", "3.0", "latest"])])

        # pylint: disable-next=protected-access
        pruned = self.mod._prune(
            "localhost:5000", "suse/kea", r"^5\.2\.\d+(-\d+)?$", kept=["5.2.3"]
        )

        self.assertEqual([], pruned)

    def test_prune_skips_tags_sharing_a_digest_with_a_kept_tag(self):
        # Registries delete by manifest digest, so deleting an alias would take
        # the tag we are keeping with it.
        # pylint: disable-next=protected-access
        self.mod._run = Mock(
            side_effect=[
                _list_tags_ok(["5.2.3", "5.2.4"]),
                Mock(returncode=0, stdout="", stderr=""),
            ]
        )
        self.mod._manifest_head = Mock(return_value=("sha256:shared", 400))

        # pylint: disable-next=protected-access
        pruned = self.mod._prune(
            "localhost:5000", "suse/kea", r"^5\.2\.\d+(-\d+)?$", kept=["5.2.4"]
        )

        self.assertEqual([], pruned)

    def test_prune_aborts_when_a_kept_tag_cannot_be_resolved(self):
        # If a kept tag's manifest cannot be read, an old tag sharing its digest
        # would be deleted by digest and take the kept tag with it.
        # pylint: disable-next=protected-access
        self.mod._run = Mock(side_effect=[_list_tags_ok(["5.2.3", "5.2.4"])])
        self.mod._manifest_head = Mock(
            side_effect=lambda _reg, _repo, ref, _mt: (
                (None, None) if ref == "5.2.4" else ("sha256:shared", 400)
            )
        )

        # pylint: disable-next=protected-access
        pruned = self.mod._prune(
            "localhost:5000", "suse/kea", r"^5\.2\.\d+(-\d+)?$", kept=["5.2.4"]
        )

        self.assertEqual([], pruned)
        # pylint: disable-next=protected-access
        delete_calls = [
            call.args[0]
            for call in self.mod._run.call_args_list
            if len(call.args[0]) > 1 and call.args[0][1] == "delete"
        ]
        self.assertEqual([], delete_calls)

    def test_prune_deletes_each_manifest_only_once(self):
        # Two stale tags naming the same manifest: deleting the first removes
        # the manifest for both, so the second must not be deleted again.
        # pylint: disable-next=protected-access
        self.mod._run = Mock(
            side_effect=[
                _list_tags_ok(["5.2.1", "5.2.2", "5.2.4"]),
                Mock(returncode=0, stdout="", stderr=""),
            ]
        )
        gone = set()

        def head(registry, repository, ref, media_type):
            # pylint: disable=unused-argument
            if ref in gone:
                return (None, None)
            if ref == "5.2.4":
                return ("sha256:keep", 400)
            return ("sha256:dup", 400)

        self.mod._manifest_head = Mock(side_effect=head)

        def delete(registry, repository, tag):
            # pylint: disable=unused-argument
            gone.add(tag)
            return True

        self.mod._delete_local_tag = Mock(side_effect=delete)

        # pylint: disable-next=protected-access
        pruned = self.mod._prune(
            "localhost:5000", "suse/kea", r"^5\.2\.\d+(-\d+)?$", kept=["5.2.4"]
        )

        # One manifest, so one deletion; the second tag went with it.
        self.assertEqual(["5.2.1"], pruned)
        self.assertEqual(1, self.mod._delete_local_tag.call_count)


class SyncRegistryTest(ContainerRegistrySyncTestBase):
    def setUp(self):
        super().setUp()
        # Reading the arch set costs its own query; those tests are about the
        # credential and persistence flow, so it is stubbed here.
        self.mod._image_arches = Mock(return_value=["amd64"])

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
                    [("5.2.4", "amd64", "sha256:aaa", 3000)],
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
            image_id=1, tag="5.2.4", arch="amd64", digest="sha256:aaa", size_bytes=3000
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
                (
                    True,
                    "5.2.4",
                    "sha256:ok",
                    10,
                    [("5.2.4", "amd64", "sha256:ok", 10)],
                    None,
                ),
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

    def test_marks_every_image_failed_when_the_credential_row_is_gone(self):
        # The registry cannot be synced at all, but each selected image still
        # has to be recorded as failed: leaving an old "success" in place would
        # report a registry nobody has been able to pull from as healthy.
        preparers = self._cursors(
            [_tracked_image(), _tracked_image(id=2)],
            uri="registry.suse.com",
            creds_id=99,
        )
        update_failed = MagicMock()
        # One failure update is prepared per selected image.
        self.mod.rhnSQL.prepare.side_effect = preparers + [update_failed, update_failed]
        # The named credential row is gone, so looking it up yields nothing.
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
                [("5.2.4", "amd64", "sha256:a", 1)],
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
