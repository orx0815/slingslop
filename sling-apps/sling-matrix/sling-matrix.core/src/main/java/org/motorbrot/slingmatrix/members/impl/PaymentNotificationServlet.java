package org.motorbrot.slingmatrix.members.impl;

import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.servlet.Servlet;
import org.apache.sling.api.SlingJakartaHttpServletRequest;
import org.apache.sling.api.SlingJakartaHttpServletResponse;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ResourceResolverFactory;
import org.apache.sling.api.servlets.SlingJakartaAllMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.motorbrot.slingmatrix.members.MembershipService;
import org.motorbrot.slingmatrix.members.payment.MembershipChange;
import org.motorbrot.slingmatrix.members.payment.PaymentProvider;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component(service = Servlet.class)
@SlingServletResourceTypes(resourceTypes = "sling-matrix/pages/loginpage", selectors = "notify", extensions = "html", methods = "POST")
public final class PaymentNotificationServlet extends SlingJakartaAllMethodsServlet {
    private static final Logger LOG = LoggerFactory.getLogger(PaymentNotificationServlet.class);
    @Reference private PaymentProviderRegistry providers;
    @Reference private ResourceResolverFactory resolvers;
    @Reference private MembershipService memberships;

    @Override
    protected void doPost(SlingJakartaHttpServletRequest request, SlingJakartaHttpServletResponse response) throws IOException {
        response.setHeader("Cache-Control", "no-store");
        String[] selectors = request.getRequestPathInfo().getSelectors();
        if (selectors.length != 2 || !selectors[1].matches("[a-zA-Z0-9_-]+")) { response.sendError(404); return; }
        PaymentProvider provider = providers.get(selectors[1]);
        if (provider == null) { response.sendError(404); return; }
        byte[] body = request.getInputStream().readNBytes(1024 * 1024 + 1);
        if (body.length > 1024 * 1024) { response.sendError(413); return; }
        Map<String, String> headers = new HashMap<>();
        Collections.list(request.getHeaderNames()).forEach(name -> headers.put(name.toLowerCase(java.util.Locale.ROOT), request.getHeader(name)));
        final List<MembershipChange> changes;
        try {
            changes = List.copyOf(provider.handleNotification(Collections.unmodifiableMap(headers), body));
        } catch (RuntimeException e) {
            response.sendError(403); return;
        }
        try (ResourceResolver resolver = resolvers.getServiceResourceResolver(Map.of(ResourceResolverFactory.SUBSERVICE, "members"))) {
            memberships.applyNotification(resolver, provider.id(), changes);
            response.setStatus(204);
        } catch (Exception e) {
            LOG.error("Unable to apply payment notification for provider {}", provider.id(), e);
            response.sendError(503);
        }
    }
}
