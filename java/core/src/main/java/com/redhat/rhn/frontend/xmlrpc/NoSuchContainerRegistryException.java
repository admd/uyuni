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
package com.redhat.rhn.frontend.xmlrpc;

import com.redhat.rhn.FaultException;

/**
 * No such container registry
 */
public class NoSuchContainerRegistryException extends FaultException {

    /**
     * Constructor
     */
    public NoSuchContainerRegistryException() {
        super(11010, "noSuchContainerRegistry", "Container registry not found");
    }

    /**
     * Constructor
     *
     * @param message exception message
     */
    public NoSuchContainerRegistryException(String message) {
        super(11010, "noSuchContainerRegistry", "Container registry not found: " + message);
    }
}
