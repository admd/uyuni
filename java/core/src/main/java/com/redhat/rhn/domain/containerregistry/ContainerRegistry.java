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
package com.redhat.rhn.domain.containerregistry;

import com.redhat.rhn.domain.BaseDomainHelper;
import com.redhat.rhn.domain.credentials.RegistryCredentials;

import org.apache.commons.lang3.builder.EqualsBuilder;
import org.apache.commons.lang3.builder.HashCodeBuilder;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * An upstream container registry Uyuni mirrors selected images from, e.g.
 * registry.opensuse.org, registry.suse.com, or a custom/private registry.
 *
 * <p>Registries are global: every organization on the server shares them,
 * because they all mirror into the same local registry namespace.</p>
 */
@Entity
@Table(name = "suseContainerRegistry")
public class ContainerRegistry extends BaseDomainHelper {

    private Long id;
    private String label;
    private String uri;
    private boolean isDefault;
    private RegistryCredentials creds;

    /**
     * @return the id
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long getId() {
        return id;
    }

    /**
     * @param idIn the id to set
     */
    public void setId(Long idIn) {
        this.id = idIn;
    }

    /**
     * @return the label
     */
    @Column(name = "label")
    public String getLabel() {
        return label;
    }

    /**
     * @param labelIn the label to set
     */
    public void setLabel(String labelIn) {
        this.label = labelIn;
    }

    /**
     * @return the uri
     */
    @Column(name = "uri")
    public String getUri() {
        return uri;
    }

    /**
     * @param uriIn the uri to set
     */
    public void setUri(String uriIn) {
        this.uri = uriIn;
    }

    /**
     * @return whether this is the registry shipped with the product, which
     * cannot be deleted and whose label and uri cannot be changed
     */
    @Column(name = "is_default")
    public boolean isDefault() {
        return isDefault;
    }

    /**
     * @param defaultIn whether this is the default registry
     */
    public void setDefault(boolean defaultIn) {
        this.isDefault = defaultIn;
    }

    /**
     * @return the creds
     */
    @ManyToOne(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    public RegistryCredentials getCreds() {
        return creds;
    }

    /**
     * @param credsIn the creds to set
     */
    public void setCreds(RegistryCredentials credsIn) {
        this.creds = credsIn;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean equals(final Object other) {
        if (!(other instanceof ContainerRegistry castOther)) {
            return false;
        }
        return new EqualsBuilder().append(label, castOther.label)
                                  .append(uri, castOther.uri)
                                  .isEquals();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int hashCode() {
        return new HashCodeBuilder().append(label)
                                    .append(uri)
                                    .toHashCode();
    }
}
