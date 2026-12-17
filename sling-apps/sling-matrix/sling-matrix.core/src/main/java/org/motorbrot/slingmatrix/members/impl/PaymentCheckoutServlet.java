package org.motorbrot.slingmatrix.members.impl;

import java.io.IOException;
import java.net.URI;
import java.util.Map;
import jakarta.servlet.Servlet;
import javax.jcr.Session;
import org.apache.jackrabbit.api.JackrabbitSession;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.sling.api.SlingJakartaHttpServletRequest;
import org.apache.sling.api.SlingJakartaHttpServletResponse;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ResourceResolverFactory;
import org.apache.sling.api.servlets.SlingJakartaAllMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.motorbrot.slingmatrix.members.MembershipService;
import org.motorbrot.slingmatrix.members.payment.PaymentProvider;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = Servlet.class)
@SlingServletResourceTypes(resourceTypes = "sling-matrix/pages/loginpage", selectors = "checkout", extensions = "html", methods = "POST")
public final class PaymentCheckoutServlet extends SlingJakartaAllMethodsServlet {
    @Reference private PaymentProviderRegistry providers;
    @Reference private ResourceResolverFactory resolvers;
    @Reference private MembershipService memberships;

    @Override
    protected void doPost(SlingJakartaHttpServletRequest request, SlingJakartaHttpServletResponse response) throws IOException {
        response.setHeader("Cache-Control", "private, no-store");
        if (!SameOrigin.check(request)) { response.sendError(403); return; }
        String[] selectors = request.getRequestPathInfo().getSelectors();
        if (selectors.length != 2 || !selectors[1].matches("[a-zA-Z0-9_-]+")) { response.sendError(404); return; }
        PaymentProvider provider = providers.get(selectors[1]);
        if (provider == null) { response.sendError(404); return; }
        String userId = request.getResourceResolver().getUserID();
        try {
            Session session = request.getResourceResolver().adaptTo(Session.class);
            Authorizable user = session instanceof JackrabbitSession ? ((JackrabbitSession) session).getUserManager().getAuthorizable(userId) : null;
            if (user == null || !user.getPath().startsWith("/home/users/sling-matrix/")) { response.sendError(403); return; }
            // Checkout needs private metadata such as externalRef, but must not
            // use the membership-changing service user's write privileges.
            try (ResourceResolver resolver = resolvers.getServiceResourceResolver(Map.of(ResourceResolverFactory.SUBSERVICE, "members-checkout"))) {
                MembershipService.Member member = memberships.list(resolver).stream().filter(m -> userId.equals(m.id())).findFirst().orElse(null);
                if (member == null) { response.sendError(404); return; }
                // Return only to this request's host; providers must not receive an arbitrary client URL.
                String scheme = "https".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto")) ? "https" : request.getScheme();
                URI returnTo = URI.create(scheme + "://" + request.getHeader("Host") + request.getResource().getPath() + ".html");
                URI destination = provider.startCheckout(member, returnTo);
                if (destination == null || !("https".equalsIgnoreCase(destination.getScheme())
                        || "http".equalsIgnoreCase(destination.getScheme()) && "localhost".equalsIgnoreCase(destination.getHost()))) {
                    response.sendError(502); return;
                }
                response.sendRedirect(destination.toString());
            }
        } catch (Exception e) {
            response.sendError(503);
        }
    }
}
