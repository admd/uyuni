<%--
SPDX-FileCopyrightText: 2026 SUSE LLC

SPDX-License-Identifier: GPL-2.0-only
--%>

<%@ taglib uri="http://rhn.redhat.com/rhn" prefix="rhn" %>
<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://struts.apache.org/tags-bean" prefix="bean" %>

<html>
<head>
</head>
<body>
    <%@ include file="/WEB-INF/pages/common/fragments/channel/channel_header.jspf" %>
    <h2>
        <rhn:icon type="header-channel-configuration" />
        <bean:message key="channel.sync.header"/>
    </h2>

    <div id="channel-sync"></div>
    <script type="text/javascript">
        window.csrfToken = '<c:out value="${csrf_token}" />';
        spaImportReactPage('channels/channel-sync')
            .then(function(module) {
                module.renderer('channel-sync', {channelId: '<c:out value="${cid}" />'})
            }
        );
    </script>
</body>
</html>
