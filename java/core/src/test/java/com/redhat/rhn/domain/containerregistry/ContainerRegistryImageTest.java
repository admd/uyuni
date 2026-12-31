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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.regex.Pattern;

public class ContainerRegistryImageTest {

    @Test
    public void testTagPatternSelectsTheSameSeriesOnly() {
        Pattern pattern = Pattern.compile(ContainerRegistryImage.tagPatternFor("5.2.1"));

        assertEquals("^5\\.2\\.\\d+(-\\d+)?$", pattern.pattern());
        assertTrue(pattern.matcher("5.2.9").matches());
        assertTrue(pattern.matcher("5.2.3-1").matches());
        assertFalse(pattern.matcher("5.3.0").matches());
        assertFalse(pattern.matcher("5x2.1").matches(), "the dot of the series must be literal");
    }

    @Test
    public void testTagPatternWithBuildSuffix() {
        assertEquals("^3\\.0-30\\.\\d+(-\\d+)?$", ContainerRegistryImage.tagPatternFor("3.0-30.15"));
    }

    @Test
    public void testTagWithoutNumericSeriesHasNoPattern() {
        assertNull(ContainerRegistryImage.tagPatternFor("latest"));
        assertNull(ContainerRegistryImage.tagPatternFor("3"));
        assertNull(ContainerRegistryImage.tagPatternFor(null));
    }
}
