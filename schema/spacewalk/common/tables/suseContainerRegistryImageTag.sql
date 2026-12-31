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

-- Every local tag currently held by a mirrored repository, for every
-- architecture the repository publishes -- including the newest tag, which is
-- also recorded on suseContainerRegistryImage itself.
-- This is a snapshot written by the sync script for display purposes; the
-- local registry remains the source of truth for what exists.
--
-- The digest and size are recorded per architecture: a tag is published as a
-- manifest list, and each of its manifests is a different image with its own
-- digest and size.
--
-- A tag may hold fewer architectures than the image selects, because upstream
-- can publish an architecture later than the others. A missing row on a
-- successfully synced tag therefore means upstream does not publish that
-- architecture; it never means a local copy failed, since a failed copy aborts
-- the whole sync before any rows are written.
CREATE TABLE suseContainerRegistryImageTag
(
    image_id    BIGINT NOT NULL
                  CONSTRAINT suse_cntregimagetag_img_fk
                      REFERENCES suseContainerRegistryImage (id)
                      ON DELETE CASCADE,
    tag         VARCHAR(128) NOT NULL,
    arch        VARCHAR(32) NOT NULL,
    digest      VARCHAR(128) NOT NULL,
    size_bytes  BIGINT,
    synced      TIMESTAMPTZ
                  DEFAULT (current_timestamp) NOT NULL,
    CONSTRAINT suse_cntregimagetag_pk
        PRIMARY KEY (image_id, tag, arch)
);
