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
 * No such mirrored repository under a container registry
 */
public class NoSuchContainerRegistryMirrorException extends FaultException {

    /**
     * Constructor
     */
    public NoSuchContainerRegistryMirrorException() {
        super(11011, "noSuchContainerRegistryMirror", "Mirrored repository not found");
    }

    /**
     * Constructor
     *
     * @param message exception message
     */
    public NoSuchContainerRegistryMirrorException(String message) {
        super(11011, "noSuchContainerRegistryMirror", "Mirrored repository not found: " + message);
    }
}
