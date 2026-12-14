/*
 * Copyright (c) 2026 SUSE LLC
 *
 * This software is licensed to you under the GNU General Public License,
 * version 2 (GPLv2). There is NO WARRANTY for this software, express or
 * implied, including the implied warranties of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. You should have received a copy of GPLv2
 * along with this software; if not, see
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.txt.
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */
package com.redhat.rhn.domain.channel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

/**
 * A package filter applied to all the repositories of a channel, before the filters of each repository.
 */
@Entity
@Table(name = "rhnChannelFilter")
public class ChannelFilter extends PackageFilter {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "cf_seq")
    @SequenceGenerator(name = "cf_seq", sequenceName = "rhn_cf_id_seq", allocationSize = 1)
    private Long id;

    @Column(name = "channel_id")
    private Long channelId;

    /**
     * @return Returns the id.
     */
    public Long getId() {
        return id;
    }

    /**
     * @param idIn The id to set.
     */
    protected void setId(Long idIn) {
        this.id = idIn;
    }

    /**
     * @return Returns the id of the channel the filter belongs to.
     */
    public Long getChannelId() {
        return channelId;
    }

    /**
     * @param channelIdIn The id of the channel the filter belongs to.
     */
    public void setChannelId(Long channelIdIn) {
        this.channelId = channelIdIn;
    }
}
