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

-- Marks whether a mirrored repository is included in the nightly default
-- container registry sync sweep. Opt-in (defaults to false): a row is only
-- flipped to true once an admin has explicitly synced it at least once via
-- the Setup Wizard page or the XML-RPC API.
BEGIN;

ALTER TABLE suseContainerRegistryMirror ADD COLUMN IF NOT EXISTS auto_sync BOOLEAN DEFAULT FALSE NOT NULL;

COMMIT;
