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

CREATE TABLE IF NOT EXISTS rhnChannelFilter
(
        id              NUMERIC NOT NULL
                        CONSTRAINT rhn_cf_id_pk PRIMARY KEY,
        channel_id      NUMERIC NOT NULL
                        CONSTRAINT rhn_cf_channel_fk
                        REFERENCES rhnChannel (id) ON DELETE CASCADE,
        sort_order      NUMERIC NOT NULL,
        flag            VARCHAR(1) NOT NULL
                        CHECK (flag IN ('+','-')),
        filter          VARCHAR(4000) NOT NULL,
        created         TIMESTAMPTZ DEFAULT(current_timestamp) NOT NULL,
        modified        TIMESTAMPTZ DEFAULT(current_timestamp) NOT NULL
);

CREATE SEQUENCE IF NOT EXISTS rhn_cf_id_seq START WITH 500;

CREATE UNIQUE INDEX IF NOT EXISTS rhn_cf_cid_so_uq
    ON rhnChannelFilter (channel_id, sort_order);
