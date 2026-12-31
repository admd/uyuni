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

INSERT INTO rhnTaskoTask (id, name, class)
  SELECT sequence_nextval('rhn_tasko_task_id_seq'), 'container-registry-sync',
         'com.redhat.rhn.taskomatic.task.ContainerRegistrySyncTask'
   WHERE NOT EXISTS (SELECT 1 FROM rhnTaskoTask WHERE name = 'container-registry-sync');

INSERT INTO rhnTaskoBunch (id, name, description, org_bunch)
  SELECT sequence_nextval('rhn_tasko_bunch_id_seq'), 'container-registry-sync-bunch',
         'Used for mirroring images of a container registry', 'Y'
   WHERE NOT EXISTS (SELECT 1 FROM rhnTaskoBunch WHERE name = 'container-registry-sync-bunch');

INSERT INTO rhnTaskoTemplate (id, bunch_id, task_id, ordering, start_if)
  SELECT sequence_nextval('rhn_tasko_template_id_seq'),
         (SELECT id FROM rhnTaskoBunch WHERE name='container-registry-sync-bunch'),
         (SELECT id FROM rhnTaskoTask WHERE name='container-registry-sync'),
         0,
         null
  WHERE NOT EXISTS (
    SELECT 1 FROM rhnTaskoTemplate
     WHERE bunch_id = (SELECT id FROM rhnTaskoBunch WHERE name='container-registry-sync-bunch')
       AND task_id = (SELECT id FROM rhnTaskoTask WHERE name='container-registry-sync'));

-- Once a day at 2am (2h after mgr-sync-refresh-default, so they don't run at the same time)
INSERT INTO rhnTaskoSchedule (id, job_label, bunch_id, active_from, cron_expr)
  SELECT sequence_nextval('rhn_tasko_schedule_id_seq'), 'container-registry-sync-default',
         (SELECT id FROM rhnTaskoBunch WHERE name='container-registry-sync-bunch'),
         current_timestamp, '0 0 2 ? * *'
   WHERE NOT EXISTS (SELECT 1 FROM rhnTaskoSchedule WHERE job_label = 'container-registry-sync-default');
commit;
