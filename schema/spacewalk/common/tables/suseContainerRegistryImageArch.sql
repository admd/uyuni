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

-- The OCI platform architectures a mirrored repository publishes locally.
--
-- A repository is mirrored as a single row, and every architecture it serves is
-- published in one manifest list under each bare tag, so the local registry can
-- be substituted for the upstream one without any arch-specific tag suffix.
-- The set lives in its own table rather than an array column to keep the
-- per-architecture rows referentially valid and joinable.
CREATE TABLE suseContainerRegistryImageArch
(
    image_id  BIGINT NOT NULL
                CONSTRAINT suse_cntregimagearch_img_fk
                    REFERENCES suseContainerRegistryImage (id)
                    ON DELETE CASCADE,
    arch      VARCHAR(32) NOT NULL,
    CONSTRAINT suse_cntregimagearch_pk
        PRIMARY KEY (image_id, arch)
);
