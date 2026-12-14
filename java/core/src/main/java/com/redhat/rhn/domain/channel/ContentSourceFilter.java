/*
 * Copyright (c) 2009--2010 Red Hat, Inc.
 *
 * This software is licensed to you under the GNU General Public License,
 * version 2 (GPLv2). There is NO WARRANTY for this software, express or
 * implied, including the implied warranties of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. You should have received a copy of GPLv2
 * along with this software; if not, see
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.txt.
 *
 * SPDX-License-Identifier: GPL-2.0-only
 *
 * Red Hat trademarks are not licensed under GPLv2. No permission is
 * granted to use or replicate Red Hat trademarks that are incorporated
 * in this software or its documentation.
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
 * ContentSourceFilter
 */
@Entity
@Table(name = "rhnContentSourceFilter")
public class ContentSourceFilter extends PackageFilter {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "csf_seq")
    @SequenceGenerator(name = "csf_seq", sequenceName = "rhn_csf_id_seq", allocationSize = 1)
    private Long id;

    @Column(name = "source_id")
    private Long sourceId;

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
     * @return Returns the sourceId.
     */
    public Long getSourceId() {
        return sourceId;
    }

    /**
     * @param sourceIdIn The sourceId to set.
     */
    public void setSourceId(Long sourceIdIn) {
        this.sourceId = sourceIdIn;
    }
}
