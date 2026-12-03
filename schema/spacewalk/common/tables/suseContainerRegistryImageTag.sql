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

-- Every local tag currently held by a mirrored repository, outside of the
-- current one (which is stored on suseContainerRegistryImage itself).
-- This is a snapshot written by the sync script for display purposes; the
-- local registry remains the source of truth for what exists.
CREATE TABLE suseContainerRegistryImageTag
(
    image_id    BIGINT NOT NULL
                  CONSTRAINT suse_cntregimagetag_img_fk
                      REFERENCES suseContainerRegistryImage (id)
                      ON DELETE CASCADE,
    tag         VARCHAR(128) NOT NULL,
    digest      VARCHAR(128) NOT NULL,
    size_bytes  BIGINT,
    synced      TIMESTAMPTZ
                  DEFAULT (current_timestamp) NOT NULL,
    CONSTRAINT suse_cntregimagetag_pk
        PRIMARY KEY (image_id, tag)
);
