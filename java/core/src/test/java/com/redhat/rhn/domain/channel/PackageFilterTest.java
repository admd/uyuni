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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

public class PackageFilterTest {

    @Test
    void parsesFlagsKeywordsAndOrder() {
        List<ChannelFilter> filters = parse("+zsh*,kernel* -zsh-html");

        assertEquals(3, filters.size());
        assertFilter(filters.get(0), "+", "zsh*", 0);
        assertFilter(filters.get(1), "+", "kernel*", 1);
        assertFilter(filters.get(2), "-", "zsh-html", 2);
    }

    @Test
    void keepsFlagForKeywordsWithoutFlag() {
        List<ChannelFilter> filters = parse("-a b,c");

        assertEquals(List.of("a", "b", "c"), filters.stream().map(ChannelFilter::getFilter).toList());
        assertTrue(filters.stream().allMatch(f -> "-".equals(f.getFlag())));
    }

    @Test
    void ignoresBlankInputAndExtraSeparators() {
        assertTrue(parse("").isEmpty());
        assertTrue(parse("   ").isEmpty());
        assertEquals(1, parse("  +a,,  ").size());
    }

    @Test
    void rejectsFirstKeywordWithoutFlag() {
        assertThrows(IllegalArgumentException.class, () -> parse("zsh*"));
    }

    @Test
    void formatIsTheInverseOfParse() {
        String text = "+zsh*,kernel* -zsh-html +vim";

        assertEquals(text, PackageFilter.format(parse(text)));
        assertEquals("", PackageFilter.format(List.of()));
    }

    private static List<ChannelFilter> parse(String text) {
        return PackageFilter.parse(text, ChannelFilter::new);
    }

    private static void assertFilter(PackageFilter filter, String flag, String keyword, int order) {
        assertEquals(flag, filter.getFlag());
        assertEquals(keyword, filter.getFilter());
        assertEquals(order, filter.getSortOrder());
    }
}
