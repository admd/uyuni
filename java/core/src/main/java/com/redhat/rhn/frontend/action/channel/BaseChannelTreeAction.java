/*
 * Copyright (c) 2009--2014 Red Hat, Inc.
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
package com.redhat.rhn.frontend.action.channel;

import com.redhat.rhn.common.db.datasource.DataResult;
import com.redhat.rhn.domain.role.RoleFactory;
import com.redhat.rhn.domain.user.User;
import com.redhat.rhn.frontend.dto.ChannelTreeNode;
import com.redhat.rhn.frontend.dto.SetupWizardProductDto.SyncStatus.SyncStage;
import com.redhat.rhn.frontend.filter.TreeFilter;
import com.redhat.rhn.frontend.listview.ListControl;
import com.redhat.rhn.frontend.struts.RequestContext;
import com.redhat.rhn.frontend.struts.RhnHelper;
import com.redhat.rhn.frontend.struts.RhnUnpagedListAction;
import com.redhat.rhn.manager.setup.ProductSyncManager;

import org.apache.struts.action.ActionForm;
import org.apache.struts.action.ActionForward;
import org.apache.struts.action.ActionMapping;

import java.util.HashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * BaseChannelTreeSetupAction
 */
public abstract class BaseChannelTreeAction extends RhnUnpagedListAction {

    /** {@inheritDoc} */
    @Override
    public ActionForward execute(ActionMapping mapping,
                                 ActionForm formIn,
                                 HttpServletRequest request,
                                 HttpServletResponse response) {

            RequestContext requestContext = new RequestContext(request);

            User user = requestContext.getCurrentUser();
            ListControl lc = new ListControl();

            filterList(lc, request, user);
            lc.setFilter(true);
            lc.setFilterColumn("name");
            lc.setCustomFilter(new TreeFilter());
            DataResult<ChannelTreeNode> dr = getDataResult(requestContext, lc);
            addSyncStages(dr);

            request.setAttribute(RequestContext.PAGE_LIST, dr);
            request.setAttribute("satAdmin", user.hasRole(RoleFactory.SAT_ADMIN));
            addAttributes(requestContext);
            return mapping.findForward(RhnHelper.DEFAULT_FORWARD);
        }

    /**
     * Sets the synchronization status of the channels synchronized from repositories, with one lookup for all.
     */
    private static void addSyncStages(DataResult<ChannelTreeNode> channels) {
        Map<Long, Boolean> neverSyncedById = new HashMap<>();
        channels.stream().filter(ChannelTreeNode::isSynchronizable)
                .forEach(c -> neverSyncedById.put(c.getId(), c.isNeverSynced()));

        Map<Long, SyncStage> stages = new ProductSyncManager().getChannelSyncStages(neverSyncedById);
        channels.stream().filter(c -> stages.containsKey(c.getId()))
                .forEach(c -> c.setSyncStage(stages.get(c.getId())));
    }

    protected abstract DataResult<ChannelTreeNode> getDataResult(
            RequestContext requestContext,
            ListControl lc);

    /* override in subclasses if needed */
    protected void addAttributes(RequestContext requestContext) {
    }
}
