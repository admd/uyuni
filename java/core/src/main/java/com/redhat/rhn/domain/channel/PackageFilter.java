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

import com.redhat.rhn.domain.BaseDomainHelper;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * A rule including (+) or excluding (-) the packages whose name matches a keyword.
 * Rules are evaluated in sort order, either per repository or per channel.
 */
@MappedSuperclass
public abstract class PackageFilter extends BaseDomainHelper {

    @Column
    private String flag;

    @Column
    private String filter;

    @Column(name = "sort_order")
    private int sortOrder;

    /**
     * @return Returns the flag.
     */
    public String getFlag() {
        return flag;
    }

    /**
     * @param flagIn The flag to set.
     */
    public void setFlag(String flagIn) {
        this.flag = flagIn;
    }

    /**
     * @return Returns the filter.
     */
    public String getFilter() {
        return filter;
    }

    /**
     * @param filterIn The filter to set.
     */
    public void setFilter(String filterIn) {
        this.filter = filterIn;
    }

    /**
     * @return Returns the sortOrder.
     */
    public int getSortOrder() {
        return sortOrder;
    }

    /**
     * @param sortOrderIn The sortOrder to set.
     */
    public void setSortOrder(int sortOrderIn) {
        this.sortOrder = sortOrderIn;
    }

    /**
     * Parse the user facing filter notation, for example "+zsh*,kernel* -zsh-html".
     * A flag applies to all the following comma separated keywords until the next flag.
     *
     * @param text the filters as typed by the user
     * @param constructor creates the empty filter of the wanted type
     * @param <T> the type of filter to create
     * @return the filters, with sort order set and without any owner
     * @throws IllegalArgumentException if the first keyword has no + or - flag
     */
    public static <T extends PackageFilter> List<T> parse(String text, Supplier<T> constructor) {
        List<T> result = new ArrayList<>();
        String flag = "";
        int order = 0;
        for (String token : text.trim().split("\\s+")) {
            String keywords = token;
            if (token.startsWith("+") || token.startsWith("-")) {
                flag = token.substring(0, 1);
                keywords = token.substring(1);
            }
            else if (flag.isEmpty() && !token.isEmpty()) {
                throw new IllegalArgumentException("repos.jsp.filters.error");
            }

            for (String keyword : keywords.split(",")) {
                if (!keyword.isEmpty()) {
                    T filter = constructor.get();
                    filter.setFlag(flag);
                    filter.setFilter(keyword);
                    filter.setSortOrder(order++);
                    result.add(filter);
                }
            }
        }
        return result;
    }

    /**
     * Format filters in the notation accepted by {@link #parse(String, Supplier)}.
     *
     * @param filters the filters, ordered by sort order
     * @return the user facing notation, empty when there are no filters
     */
    public static String format(List<? extends PackageFilter> filters) {
        StringBuilder result = new StringBuilder();
        String currentFlag = "";
        for (PackageFilter filter : filters) {
            if (currentFlag.equals(filter.getFlag())) {
                result.append(',');
            }
            else {
                currentFlag = filter.getFlag();
                result.append(result.length() > 0 ? " " : "").append(currentFlag);
            }
            result.append(filter.getFilter());
        }
        return result.toString();
    }
}
